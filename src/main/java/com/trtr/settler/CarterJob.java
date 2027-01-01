package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.trtr.barge.BargeEntity;
import com.trtr.component.Weights;
import com.trtr.engine.Lorry;
import com.trtr.haulage.OxCart;
import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.HaulageRules;
import com.trtr.process.RoadRules;
import com.trtr.process.Way;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * 车夫与船工（docs/021 职业表"路线旗：在两个仓库之间运货"）。工位是一面连好线的路线旗（{@link RouteFlagBlock}）：
 * 他把这面旗旁边 {@value #REACH} 格内容器（箱、桶、筐、独轮车）里的东西装上，运到另一面旗旁边的容器里卸下；
 * 那一头要是在一面仓库旗的范围里，就直接入那处仓库，公共的、工地的都一样。空身一趟最多背一身（九叠）。卸不下的留着等地方。
 *
 * <ul>
 * <li>车夫（陆路）：平时真的走过去。居民在路面上走得快（夯土 ×1.15、碎石 ×1.3、石板 ×1.5，见
 * {@link RoadRules}），所以修路就是缩短一趟的时间；{@link #tripTicks} 给出按沿途路面算的一趟刻数。</li>
 * <li>船工（水路）：两头都是码头（旗旁有立在水边的系船柱）时这条线走水路。他不寻路：装好货等够一趟船的时间
 * （{@link RoadRules#boatTicks}），人和货就到了另一头；空船回来也一样。</li>
 * <li>陆路中间有一段停着（两头各有人值班、中间没有）：那一段走进去就动不了，也照船工的办法，等够走这么远的时间，
 * 连人带货带车出现在另一头（{@link #across}）。那一头到时候要是停了，他就守着货等。</li>
 * </ul>
 * <p>有车有船就用（{@link Haul}）：旗边 {@value Haul#REACH} 格内停着一辆套好牲口的牛车，车夫把它装满（54 格），走在牲口前面领到另一头，
 * 卸完再把空车领回来；牲口慢，他走几步等一等。码头边泊着一条驳船，两头水面连得通，船工就装它（108 格），连船带货过去，空船回来，
 * 一趟的时间按驳船的速度算。卸不下的留在车船上等地方，不扔。没有车船照旧自己背。
 * 旗边停着加了油的载货汽车（engine.Lorry），他就不用牛车：坐上去开过去，油从旁边的桶里自己加；没有两格宽的路开不过去，再换回牛车。
 * "带徒弟"：主人亲手连过一条路线（两头都自己走到过），或者自己走到过邻镇（{@link Ways}）。
 */
public class CarterJob extends Profession {
    public static final int REACH = 2;
    private final boolean boat;

    CarterJob(String id, boolean boat) {
        super(id);
        this.boat = boat;
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.ROUTE_FLAG.get()) && Facilities.isDock(level, pos) == boat;
    }

    /** 旗旁边可以装卸的容器。 */
    public static List<IItemHandler> containers(ServerLevel level, BlockPos flag) {
        List<IItemHandler> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(flag.offset(-REACH, -1, -REACH), flag.offset(REACH, 1, REACH))) {
            if (!level.isLoaded(pos)) continue;
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity == null) continue;
            BlockState state = level.getBlockState(pos);
            IItemHandler handler = entity instanceof Container container ? new InvWrapper(container)
                    : state.is(Store.STORAGE) || state.is(MineWorksModule.WHEELBARROW.get())
                            ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos.immutable(), null) : null;
            if (handler != null) found.add(handler);
        }
        return found;
    }

    private static boolean anything(List<IItemHandler> handlers) {
        for (IItemHandler handler : handlers) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                if (!handler.getStackInSlot(slot).isEmpty()) return true;
            }
        }
        return false;
    }

    /** 这条路线陆路走一趟的刻数：按两头之间直线上的路面。 */
    public static int tripTicks(ServerLevel level, BlockPos from, BlockPos to) {
        return RoadRules.tripTicks(Math.sqrt(from.distSqr(to)), Facilities.meanSpeed(level, from, to));
    }

    @Nullable
    private static BlockPos otherEnd(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        BlockPos end = settlement == null ? null : settlement.routeEnd(station);
        return end != null && Awake.at(level, end) && level.getBlockState(end).is(SettlerModule.ROUTE_FLAG.get()) ? end : null;
    }

    // ---- 走不过去的路

    /** 正往哪面旗去，到那里是哪一刻（游戏刻）：存着，重启、被打断都接着算。 */
    private static final String BOUND_FOR = "bound_for";
    private static final String ARRIVES = "arrives";
    /** 那一头停着：隔这么久再看一眼。 */
    private static final int LOOK_AGAIN = 100;

    /**
     * 不走路的一趟：人在 from 旗边等够 ticks 刻，然后 arrive。时间只看路，不看他手脚快慢。
     * 到了时候那一头却停着，或者 arrive 说到不了，就带着货接着等：东西不能送进没加载的区块里。
     */
    private static Task across(SettlerEntity worker, ServerLevel level, BlockPos from, BlockPos to, int ticks, java.util.function.BooleanSupplier arrive) {
        var data = worker.jobData();
        long now = level.getGameTime();
        if (!data.contains(ARRIVES) || data.getLong(BOUND_FOR) != to.asLong()) {
            data.putLong(BOUND_FOR, to.asLong());
            data.putLong(ARRIVES, now + ticks);
        }
        long left = Math.max(data.getLong(ARRIVES) - now, Awake.at(level, to) ? 1 : LOOK_AGAIN);
        return new Task(from, (int) Math.ceil(left * worker.output()), () -> { // WorkGoal divides by his output again
            if (Awake.at(level, to) && arrive.getAsBoolean()) data.remove(ARRIVES);
            else data.putLong(ARRIVES, level.getGameTime() + LOOK_AGAIN);
        });
    }

    /** 走陆路从 from 到 to，中间隔着停着的地。vehicle 是带着的车，没有是 null。车上的油不够返回 null。 */
    @Nullable
    private static Task overland(SettlerEntity worker, ServerLevel level, BlockPos from, BlockPos to, @Nullable Entity vehicle) {
        double distance = Math.sqrt(from.distSqr(to)), quality = Facilities.meanQuality(level, from, to);
        int ticks = vehicle instanceof Lorry lorry ? lorry.tripTicks(distance, quality)
                : vehicle instanceof OxCart cart ? RoadRules.cartTicks(distance, quality, cart.animal() instanceof AbstractHorse, Weights.kg(cart))
                : tripTicks(level, from, to);
        if (vehicle instanceof Lorry lorry && !lorry.isEmpty() && !lorry.fuelledFor(distance, quality)) {
            report(worker, level, "message.trtr.carter_no_fuel");
            return null;
        }
        return across(worker, level, from, to, ticks, () -> {
            // Somebody may have taken the cart while he waited, or be sitting in it: then he starts afresh with what there is.
            if (vehicle != null && Haul.wagon(worker, level, from) != vehicle) return true;
            if (!Haul.arrive(level, worker, vehicle, to)) {
                report(worker, level, "message.trtr.carter_no_parking");
                return false;
            }
            settled(worker);
            if (vehicle instanceof Lorry lorry) lorry.burnTrip(distance, quality);
            if (vehicle == null) Haul.unload(worker.inventory(), landing(worker, level, to), false);
            return true;
        });
    }

    // ---- 商队：没连线的路线旗立在集市摊位旁，就是通往邻镇的商路（docs/021 邻近聚落"派车夫、船工定期贸易"）

    /** 这一趟走到哪一步：没有、正往那边去、买卖做完了正往回走、到家了还没卸。 */
    private static final String CARAVAN = "caravan";
    private static final int HOMEWARD = 3;
    private static final int UNLOADING = 4;
    /** 牛车、汽车这一趟走到哪一步。 */
    private static final String TRIP = "trip";
    private static final int IDLE = 0;
    private static final int OUT = 1;
    private static final int BACK = 2;

    private static boolean byStall(ServerLevel level, BlockPos flag) {
        return Work.nearest(level, flag, 3, 1, flag, (pos, state) -> state.is(SettlerModule.MARKET_STALL.get())) != null;
    }

    /** 单程的刻数：走的是有人走通过的那条路（{@link Ways}），快慢看路面、看赶的什么车、车上的货多重。 */
    private static int wayTicks(Way way, @Nullable Entity vehicle) {
        double metres = way.length();
        return (int) Math.ceil(vehicle instanceof BargeEntity barge ? RoadRules.bargeTicks(metres, Weights.kg(barge.cargo()))
                : vehicle instanceof Lorry lorry ? lorry.tripTicks(metres, way.quality())
                : vehicle instanceof OxCart cart ? way.cartTicks() / HaulageRules.cartPace(Weights.kg(cart)) / (cart.animal() instanceof AbstractHorse ? HaulageRules.HORSE_FACTOR : 1)
                : way.walkTicks());
    }

    /** 人不在家，走 ticks 刻以后做 arrive。时间只看路，不看他手脚快慢；到的时刻存着，重启了接着算。 */
    private static Task underway(SettlerEntity worker, ServerLevel level, BlockPos station, int ticks, Runnable arrive) {
        var data = worker.jobData();
        if (!data.contains(ARRIVES)) data.putLong(ARRIVES, level.getGameTime() + ticks);
        long left = Math.max(1, data.getLong(ARRIVES) - level.getGameTime());
        return new Task(station, (int) Math.ceil(left * worker.output()), () -> {
            data.remove(ARRIVES);
            arrive.run();
        });
    }

    @Nullable
    private Task caravan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || settlement.neighbour() == null || !byStall(level, station)) return null;
        Town town = settlement.neighbour();
        Way way = boat ? settlement.waterWay() : settlement.landWay();
        if (way == null) {
            report(worker, level, "message.trtr.caravan_no_water_way");
            return null;
        }
        // The goods travel in the lorry, cart or barge that stands by the flag, or on his back.
        Entity found = boat ? Haul.barge(worker, level, station) : Haul.wagon(worker, level, station);
        Entity vehicle = found instanceof Lorry lorry && lorry.isEmpty() && !lorry.fuelledFor(2 * way.length(), way.quality())
                ? Haul.cart(worker, level, station) : found;
        Container hold = vehicle instanceof BargeEntity barge ? barge.cargo() : vehicle instanceof Container wagon ? wagon : worker.inventory();
        var data = worker.jobData();
        switch (data.getInt(CARAVAN)) {
            case OUT:
                return underway(worker, level, station, wayTicks(way, vehicle), () -> {
                    if (vehicle instanceof Lorry lorry) lorry.burnTrip(way.length(), way.quality());
                    Trading.caravan(level, settlement, hold);
                    data.putInt(CARAVAN, HOMEWARD);
                });
            case HOMEWARD:
                return underway(worker, level, station, wayTicks(way, vehicle), () -> {
                    if (vehicle instanceof Lorry lorry) lorry.burnTrip(way.length(), way.quality());
                    data.putInt(CARAVAN, UNLOADING);
                });
            case UNLOADING:
                return new Task(station, 20, () -> {
                    Haul.unload(worker.inventory(), settlement.store(level).chests(), false);
                    Haul.unload(hold, settlement.store(level).chests(), false);
                    net.minecraft.world.Containers.dropContents(level, station, worker.inventory());
                    data.putInt(CARAVAN, IDLE);
                });
            default:
        }
        java.util.function.Predicate<ItemStack> wanted = stack -> Trading.worthCarrying(level, town, stack);
        if (Haul.load(containers(level, station), hold, wanted, true)) {
            return new Task(station, 20, () -> {
                if (vehicle != null) Haul.claim(vehicle, worker);
                Haul.load(containers(level, station), hold, wanted, false);
            });
        }
        if (Haul.stacks(hold) == 0) return null;
        boolean any = false;
        for (int slot = 0; slot < hold.getContainerSize(); slot++) any |= !hold.getItem(slot).isEmpty() && wanted.test(hold.getItem(slot));
        if (!any) { // left on board because the store was full
            return Haul.unload(hold, settlement.store(level).chests(), true)
                    ? new Task(station, 20, () -> Haul.unload(hold, settlement.store(level).chests(), false)) : null;
        }
        settled(worker);
        data.putInt(CARAVAN, OUT);
        return caravan(worker, level, station);
    }

    // ---- 牛车、汽车和驳船

    /** 另一头卸货的地方：在仓库旗范围里就是那处仓库，否则是旗边的容器。 */
    private static List<IItemHandler> landing(SettlerEntity worker, ServerLevel level, BlockPos end) {
        Settlement settlement = worker.settlement();
        BlockPos flag = settlement == null ? null : settlement.storageFlags().stream().filter(storage -> Math.abs(storage.getX() - end.getX()) <= Store.RADIUS
                        && Math.abs(storage.getZ() - end.getZ()) <= Store.RADIUS && Math.abs(storage.getY() - end.getY()) <= 2)
                .min(java.util.Comparator.comparingDouble(storage -> storage.distSqr(end))).orElse(null);
        return flag != null ? settlement.store(level, flag).chests() : containers(level, end);
    }

    /** 领着牛车、开着汽车走一趟：装满 → 到那头 → 卸 → 空车回来。 */
    @Nullable
    private <T extends Entity & Container> Task withWagon(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos end, T cart) {
        var data = worker.jobData();
        Haul.claim(cart, worker);
        if (data.getInt(TRIP) == OUT && cart.isEmpty()) data.putInt(TRIP, BACK);
        if (data.getInt(TRIP) == OUT) {
            if (Haul.near(cart, end) && !Haul.unload(cart, landing(worker, level, end), true)) return null; // no room there: wait
            if (!Haul.near(cart, end) && !Awake.joined(level, worker.blockPosition(), end)) return overland(worker, level, station, end, cart);
            return new Task(end, 20 + 2 * Haul.stacks(cart), () -> {
                if (Haul.near(cart, end)) Haul.unload(cart, landing(worker, level, end), false);
            });
        }
        if (data.getInt(TRIP) == BACK || !Haul.near(cart, station)) {
            data.putInt(TRIP, BACK);
            if (Haul.near(cart, station)) data.putInt(TRIP, IDLE);
            else if (!Awake.joined(level, worker.blockPosition(), station)) return overland(worker, level, end, station, cart);
            else return new Task(station, 1, () -> { });
        }
        if (Haul.load(containers(level, station), cart, stack -> true, true)) {
            return new Task(station, 40, () -> Haul.load(containers(level, station), cart, stack -> true, false));
        }
        if (cart.isEmpty()) return null;
        data.putInt(TRIP, OUT);
        return withWagon(worker, level, station, end, cart);
    }

    /** 他正往 target 去时每刻调用：领着牛车让牲口跟上，或者坐上汽车开过去。返回 true 是这一刻他自己不走路。 */
    boolean leading(SettlerEntity worker, BlockPos target) {
        if (boat || worker.jobData().getInt(TRIP) == IDLE || !(worker.level() instanceof ServerLevel level) || worker.workstation() == null) {
            return false;
        }
        Entity wagon = Haul.wagon(worker, level, worker.workstation(), otherEnd(worker, level, worker.workstation()));
        return wagon instanceof Lorry lorry ? Haul.driveOn(worker, lorry, target) : wagon instanceof OxCart cart && Haul.leadOn(worker, cart);
    }

    /** 驾着驳船走一趟；这条船去不了（没有泊位、水道不通）返回 null，照旧空手划小船。 */
    @Nullable
    private static Task withBarge(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos end, BargeEntity barge) {
        boolean far = Haul.distance(barge, end) < Haul.distance(barge, station);
        double distance = Math.sqrt(station.distSqr(end));
        int sail = RoadRules.bargeTicks(distance, Weights.kg(barge.cargo()));
        if (far) {
            if (barge.cargo().isEmpty()) {
                return across(worker, level, end, station, sail, () -> {
                    Haul.sail(level, barge, station);
                    return arrive(worker, station);
                });
            }
            List<IItemHandler> landing = landing(worker, level, end);
            return Haul.unload(barge.cargo(), landing, true)
                    ? new Task(end, 20 + 2 * Haul.stacks(barge.cargo()), () -> Haul.unload(barge.cargo(), landing(worker, level, end), false)) : null;
        }
        if (Haul.load(containers(level, station), barge.cargo(), stack -> true, true)) {
            return new Task(station, 40, () -> {
                Haul.claim(barge, worker);
                Haul.load(containers(level, station), barge.cargo(), stack -> true, false);
            });
        }
        return barge.cargo().isEmpty() ? null : across(worker, level, station, end, sail, () -> {
            Haul.sail(level, barge, end);
            return arrive(worker, end);
        });
    }

    private static final String CHANNEL = "channel_open_until";

    /** 驳船到不到得了：两边都有泊位、水道连着。看过通的，一分钟内不再看。 */
    private static boolean passable(SettlerEntity worker, ServerLevel level, BargeEntity barge, BlockPos station, BlockPos end) {
        if (level.getGameTime() < worker.jobData().getLong(CHANNEL)) return true;
        var here = Haul.berth(level, barge, station);
        var there = Haul.berth(level, barge, end);
        if (here == null || there == null || !Haul.connected(level, here, there)) return false;
        worker.jobData().putLong(CHANNEL, level.getGameTime() + 1200);
        return true;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement != null && settlement.routeEnd(station) == null) return caravan(worker, level, station);
        BlockPos end = otherEnd(worker, level, station);
        if (end == null) return null; // the other end stands still: he waits, with what he carries
        boolean there = worker.blockPosition().distSqr(end) < worker.blockPosition().distSqr(station);
        if (worker.carriedCount() == 0) {
            if (boat) {
                BargeEntity barge = Haul.barge(worker, level, station, end);
                if (barge != null && (!barge.cargo().isEmpty() || anything(containers(level, station)) || Haul.distance(barge, end) < Haul.distance(barge, station))
                        && passable(worker, level, barge, station, end)) {
                    return withBarge(worker, level, station, end, barge);
                }
            } else {
                Entity wagon = wagon(worker, level, station, end, there);
                if (wagon instanceof Lorry lorry) return withWagon(worker, level, station, end, lorry);
                if (wagon instanceof OxCart cart) return withWagon(worker, level, station, end, cart);
                worker.jobData().putInt(TRIP, IDLE);
            }
        }
        int sail = RoadRules.boatTicks(Math.sqrt(station.distSqr(end)));
        if (worker.carriedCount() > 0) {
            if (there || !boat && Awake.joined(level, worker.blockPosition(), end)) {
                // No room for any of it: he waits with it, as the carts do.
                return Haul.unload(worker.inventory(), landing(worker, level, end), true)
                        ? new Task(end, 20, () -> Haul.unload(worker.inventory(), landing(worker, level, end), false)) : null;
            }
            // 船工先真的走到码头旗再开船（docs/021"船工不寻路"已补）：Task 的位置是旗，WorkGoal 会带他走过去。
            return boat ? across(worker, level, station, end, sail, () -> {
                arrive(worker, end);
                Haul.unload(worker.inventory(), landing(worker, level, end), false);
                return true;
            }) : overland(worker, level, station, end, null);
        }
        if (there && boat) return across(worker, level, end, station, sail, () -> arrive(worker, station)); // the empty boat comes back from the far dock
        if (there && !Awake.joined(level, worker.blockPosition(), station)) return overland(worker, level, end, station, null);
        if (!anything(containers(level, station))) return null;
        return new Task(station, 20, () -> Haul.load(containers(level, station), worker.inventory(), stack -> true, false));
    }

    /**
     * 这一趟用的车。隔着停着的地，只用和他在同一头的；空着的汽车，油要够来回，不然套牛车去：那一头不一定有油。
     */
    @Nullable
    private static Entity wagon(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos end, boolean there) {
        if (Awake.joined(level, station, end)) return Haul.wagon(worker, level, station, end);
        BlockPos here = there ? end : station;
        Entity wagon = Haul.wagon(worker, level, here);
        return !there && wagon instanceof Lorry lorry && lorry.isEmpty() && !lorry.fuelledFor(2 * Math.sqrt(station.distSqr(end)), Facilities.meanQuality(level, station, end))
                ? Haul.cart(worker, level, here) : wagon;
    }

    private static boolean arrive(SettlerEntity worker, BlockPos flag) {
        return Haul.arrive((ServerLevel) worker.level(), worker, null, flag);
    }
}
