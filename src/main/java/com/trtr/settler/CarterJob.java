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
import com.trtr.storage.ToteItem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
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
 * <p>不空着回来：卸完货，起点那处仓库的常备牌（{@link Stockroom}）还缺什么，那一头又拿得出来的，就捎回去。矿上挂一块“支护木 32”，
 * 运矿的车回程就带支护木。走完一个来回，两个方向各运了多少、花了多久记在旗上（{@link Settlement.Run}），一吨货的真运费自己算得出来。
 *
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

    /** 这辆车船有没有车夫、船工在用：有就由他自己装卸，别人不插手。 */
    public static boolean crewed(ServerLevel level, Entity vehicle) {
        return Haul.crewed(level, vehicle);
    }

    /** 自家这处，和同一个主人管的别处：几处聚落之间的车两头都装得、卸得。 */
    private static boolean ours(@Nullable Settlement settlement, Settlement other) {
        return other == settlement || settlement != null && other.canManage(settlement.owner());
    }

    /** 旗旁边往外运得走的：在仓库里的，常备的、别人留着的、合同要的都留下；封着的周转箱整箱拿。 */
    private static List<Store.Free> loads(SettlerEntity worker, ServerLevel level, BlockPos flag) {
        Settlement settlement = worker.settlement();
        return Store.around(level, flag, REACH, 1, worker.getUUID(), owner -> ours(settlement, owner), holder -> true, true);
    }

    /** 旗旁边卸得进货的容器。 */
    private static List<IItemHandler> containers(ServerLevel level, BlockPos flag) {
        List<IItemHandler> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(flag.offset(-REACH, -1, -REACH), flag.offset(REACH, 1, REACH))) {
            BlockEntity entity = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
            if (entity == null) continue;
            IItemHandler handler = Store.storage(level, pos.immutable(), entity);
            if (handler == null && level.getBlockState(pos).is(MineWorksModule.WHEELBARROW.get())) handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos.immutable(), null);
            if (handler != null) found.add(handler);
        }
        return found;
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
        return new Task(from, 0, data.getLong(ARRIVES), () -> {
            if (Awake.at(level, to) && arrive.getAsBoolean()) data.remove(ARRIVES);
            else data.putLong(ARRIVES, level.getGameTime() + LOOK_AGAIN);
        });
    }

    /** 走陆路从 from 到 to，中间隔着停着的地。vehicle 是带着的车，没有是 null。车上的油不够返回 null。 */
    @Nullable
    private static Task overland(SettlerEntity worker, ServerLevel level, BlockPos from, BlockPos to, @Nullable Entity vehicle) {
        double distance = Math.sqrt(from.distSqr(to)), quality = Facilities.meanQuality(level, from, to);
        int ticks = vehicle instanceof Lorry lorry ? lorry.tripTicks(distance, quality)
                : vehicle instanceof OxCart cart ? RoadRules.cartTicks(distance, quality, cart.beast(), Weights.kg(cart))
                : tripTicks(level, from, to);
        if (vehicle instanceof Lorry lorry && !lorry.isEmpty() && !lorry.fuelledFor(distance, quality)) {
            report(worker, level, "message.trtr.carter_no_fuel");
            return waits(worker, "no_fuel");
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
            if (vehicle instanceof OxCart cart) cart.rolled(RoadRules.rolling(quality), distance);
            return true;
        });
    }

    // ---- 商队：没连线的路线旗立在集市摊位旁，就是通往邻镇的商路（docs/021 邻近聚落"派车夫、船工定期贸易"）

    /** 这一趟走到哪一步：没有、正往那边去、买卖做完了正往回走、到家了还没卸。 */
    private static final String CARAVAN = "caravan";
    /** 去的是哪座镇子。 */
    private static final String TOWN = "town";
    private static final int HOMEWARD = 3;
    private static final int UNLOADING = 4;
    /** 牛车、汽车这一趟走到哪一步。 */
    private static final String TRIP = "trip";
    private static final int IDLE = 0;
    private static final int OUT = 1;
    private static final int BACK = 2;

    static boolean byStall(ServerLevel level, BlockPos flag) {
        return Work.nearest(level, flag, 3, 1, flag, (pos, state) -> state.is(SettlerModule.MARKET_STALL.get())) != null;
    }

    /** 单程的刻数：走的是有人走通过的那条路（{@link Ways}），快慢看路面、看赶的什么车、车上的货多重。 */
    private static int wayTicks(Way way, @Nullable Entity vehicle) {
        double metres = way.length();
        return (int) Math.ceil(vehicle instanceof BargeEntity barge ? RoadRules.bargeTicks(metres, Weights.kg(barge.cargo()))
                : vehicle instanceof Lorry lorry ? lorry.tripTicks(metres, way.quality())
                : vehicle instanceof OxCart cart ? way.cartTicks(cart.beast(), Weights.kg(cart))
                : way.walkTicks());
    }

    /** 人不在家，走 ticks 刻以后做 arrive。时间只看路，不看他手脚快慢；到的时刻存着，重启了接着算。 */
    private static Task underway(SettlerEntity worker, ServerLevel level, BlockPos station, int ticks, Runnable arrive) {
        var data = worker.jobData();
        if (!data.contains(ARRIVES)) data.putLong(ARRIVES, level.getGameTime() + ticks);
        return new Task(station, 0, data.getLong(ARRIVES), () -> {
            data.remove(ARRIVES);
            arrive.run();
        });
    }

    @Nullable
    private Task caravan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || settlement.neighbour() == null || !byStall(level, station)) return null;
        // Where he is bound for is written on the flag; a caravan on the road goes on to where it set out for.
        Town town = worker.jobData().getInt(CARAVAN) == IDLE ? settlement.boundFor(station) : settlement.town(worker.jobData().getInt(TOWN));
        Way way = boat ? settlement.waterWay(town) : settlement.landWay(town);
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
                    Trading.caravan(level, settlement, town, hold, vehicle != null);
                    data.putDouble(KG_BACK, Weights.kg(hold));
                    data.putInt(CARAVAN, HOMEWARD);
                });
            case HOMEWARD:
                return underway(worker, level, station, wayTicks(way, vehicle), () -> {
                    if (vehicle instanceof Lorry lorry) lorry.burnTrip(way.length(), way.quality());
                    data.putInt(CARAVAN, UNLOADING);
                });
            case UNLOADING:
                double ashore = Haul.unload(hold, settlement.store(level).chests(), HaulageRules.SPELL_KG, true);
                if (ashore > 0) return new Task(station, HaulageRules.handlingTicks(ashore), () -> Haul.unload(hold, settlement.store(level).chests(), HaulageRules.SPELL_KG, false));
                return new Task(station, 20, () -> {
                    if (hold != worker.inventory()) Haul.unload(worker.inventory(), settlement.store(level).chests(), Double.MAX_VALUE, false);
                    for (int slot = 0; slot < worker.inventory().getContainerSize(); slot++) { // his arms are full: the rest he sets down here
                        ItemStack rest = worker.inventory().getItem(slot);
                        if (!ToteItem.open(rest) || !ToteItem.empty(rest)) net.minecraft.world.Containers.dropItemStack(level, station.getX(), station.getY(), station.getZ(), worker.inventory().removeItemNoUpdate(slot));
                    }
                    data.putInt(CARAVAN, IDLE);
                    arrived(worker, level, station);
                });
            default:
        }
        // What a contract asks for is set aside in the store; the rest of the load is what stands by the flag.
        Haul.Order order = Contracts.shipment(level, settlement, town, wayTicks(way, vehicle) / 24000.0);
        Haul.Order goods = Haul.Order.of(stack -> Trading.worthCarrying(level, town, stack));
        List<Store.Free> kept = settlement.store(level).shipping().shelves();
        double kg = Haul.load(kept, hold, vehicle, order, HaulageRules.SPELL_KG, true);
        boolean contract = kg > 0;
        if (!contract) kg = Haul.load(loads(worker, level, station), hold, vehicle, goods, HaulageRules.SPELL_KG, true);
        if (kg > 0) {
            return new Task(station, HaulageRules.handlingTicks(kg), () -> {
                if (vehicle != null) Haul.claim(vehicle, worker);
                if (contract) Haul.load(settlement.store(level).shipping().shelves(), hold, vehicle, order, HaulageRules.SPELL_KG, false);
                else Haul.load(loads(worker, level, station), hold, vehicle, goods, HaulageRules.SPELL_KG, false);
            });
        }
        boolean fetching = !Haul.laden(hold);
        if (fetching && !Trading.worthFetching(level, settlement, town)) return null;
        if (!fetching && Haul.aboard(hold, stack -> goods.wants(stack) > 0 || Contracts.wants(level, settlement, town, stack)) == 0) { // left on board because the store was full
            double back = Haul.unload(hold, settlement.store(level).chests(), HaulageRules.SPELL_KG, true);
            return back > 0 ? new Task(station, HaulageRules.handlingTicks(back), () -> Haul.unload(hold, settlement.store(level).chests(), HaulageRules.SPELL_KG, false)) : null;
        }
        settled(worker);
        data.putInt(CARAVAN, OUT);
        data.putInt(TOWN, town.id());
        data.putLong(SET_OUT, level.getGameTime());
        data.putDouble(KG_OUT, Weights.kg(hold));
        return caravan(worker, level, station);
    }

    // ---- 牛车、汽车和驳船

    /** 卸货的地方：在仓库旗范围里就是那处仓库，否则是旗边的容器。 */
    private static List<IItemHandler> landing(SettlerEntity worker, ServerLevel level, BlockPos end) {
        Store store = landed(worker, level, end);
        return store != null ? store.chests() : containers(level, end);
    }

    /** end 这面旗在哪处仓库的范围里；不在返回 null。 */
    @Nullable
    private static Store landed(SettlerEntity worker, ServerLevel level, BlockPos end) {
        Store found = null;
        double nearest = Double.MAX_VALUE;
        for (Settlement settlement : SettlementData.get(level).all()) {
            if (!ours(worker.settlement(), settlement)) continue;
            for (BlockPos flag : settlement.storageFlags()) {
                if (Math.abs(flag.getX() - end.getX()) > Store.RADIUS || Math.abs(flag.getZ() - end.getZ()) > Store.RADIUS || Math.abs(flag.getY() - end.getY()) > 2
                        || flag.distSqr(end) >= nearest) continue;
                nearest = flag.distSqr(end);
                found = settlement.store(level, flag);
            }
        }
        return found;
    }

    /** 这一趟是什么时候动身的，去的时候装了多少、回来捎了多少，千克。 */
    private static final String SET_OUT = "set_out";
    private static final String KG_OUT = "kg_out";
    private static final String KG_BACK = "kg_back";

    /**
     * 走一趟：装满 → 到那头 → 卸 → 捎上这头仓库缺的常备货 → 回来 → 卸。背着、赶着牛车、开着汽车、驾着船都是这一趟，
     * 不一样的只有怎么过去。vehicle 是车船，背着走是 null。
     */
    @Nullable
    private Task trip(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos end, @Nullable Entity vehicle, Container hold) {
        var data = worker.jobData();
        int trip = data.getInt(TRIP);
        boolean laden = Haul.laden(hold);
        if (vehicle != null) Haul.claim(vehicle, worker);
        // An old save, or a cart found at the other end or on the way.
        if (trip == IDLE && !reached(worker, vehicle, station, end)) trip = laden && reached(worker, vehicle, end, station) ? OUT : BACK;
        if (trip == OUT && !laden) trip = BACK; // unloaded there, by him or by somebody else
        if (trip == BACK && !laden && reached(worker, vehicle, station, end)) {
            arrived(worker, level, station);
            trip = IDLE;
        }
        data.putInt(TRIP, trip);
        if (trip == IDLE) {
            Task load = loading(worker, level, station, vehicle, hold, Haul.Order.EVERYTHING);
            if (load != null) return load;
            if (!laden) return waits(worker, "no_goods");
            data.putInt(TRIP, trip = OUT);
            data.putLong(SET_OUT, level.getGameTime());
            data.putDouble(KG_OUT, Weights.kg(hold));
            data.putDouble(KG_BACK, 0);
        }
        if (trip == BACK && reached(worker, vehicle, end, station) && landed(worker, level, station) instanceof Store home) {
            // What the cards at the other end still want, if it can be spared here: he does not go back empty.
            Task load = loading(worker, level, end, vehicle, hold, Haul.lacking(home, hold));
            if (load != null) return new Task(load.target(), load.playerTicks(), () -> {
                load.action().run();
                data.putDouble(KG_BACK, Haul.laden(hold) ? Weights.kg(hold) : 0);
            });
        }
        BlockPos goal = trip == OUT ? end : station, from = trip == OUT ? station : end;
        boolean there = reached(worker, vehicle, goal, from);
        if (there || joined(worker, level, goal)) {
            double ashore = there && laden ? Haul.unload(hold, landing(worker, level, goal), HaulageRules.SPELL_KG, true) : 0;
            if (there && laden && ashore <= 0) { // no room for any of it: he waits with it
                if (trip == OUT || loading(worker, level, station, vehicle, hold, Haul.Order.EVERYTHING) == null) return waits(worker, trip == OUT ? "no_room_there" : "no_room_here");
                data.putInt(TRIP, IDLE); // what is to go out is what fills the store: he takes that away first
                return trip(worker, level, station, end, vehicle, hold);
            }
            waits(worker, "");
            return new Task(goal, laden ? HaulageRules.handlingTicks(there ? ashore : Math.min(HaulageRules.SPELL_KG, Weights.kg(hold))) : 1, () -> {
                if (vehicle == null || Haul.near(vehicle, goal)) discharge(worker, level, station, goal, hold);
            });
        }
        waits(worker, "");
        return boat ? sail(worker, level, from, goal, vehicle) : overland(worker, level, from, goal, vehicle);
    }

    /** 在 flag 这头再装一口气；没得装、装不下了是 null。 */
    @Nullable
    private static Task loading(SettlerEntity worker, ServerLevel level, BlockPos flag, @Nullable Entity vehicle, Container hold, Haul.Order order) {
        double kg = Haul.load(loads(worker, level, flag), hold, vehicle, order, HaulageRules.SPELL_KG, true);
        if (kg <= 0) return null;
        waits(worker, "");
        return new Task(flag, HaulageRules.handlingTicks(kg), () -> Haul.load(loads(worker, level, flag), hold, vehicle, order, HaulageRules.SPELL_KG, false));
    }

    private static final String WAITS = "waits";

    /** 记下他在等什么，路线旗上看得到。总是返回 null：没事可做。 */
    @Nullable
    private static Task waits(SettlerEntity worker, String why) {
        worker.jobData().putString(WAITS, why);
        return null;
    }

    /** 守着这条线的车夫此刻在做什么：等什么，还是在路上。 */
    public static Component doing(SettlerEntity worker) {
        var data = worker.jobData();
        String why = data.getString(WAITS);
        return Component.translatable("message.trtr.route_carter", worker.getName(), Component.translatable("message.trtr.route."
                + (!why.isEmpty() ? why : data.contains(ARRIVES) ? data.getInt(CARAVAN) == HOMEWARD ? "back" : "on_the_way" : data.getInt(TRIP) == OUT ? "out" : data.getInt(TRIP) == BACK ? "back" : "loading")));
    }

    /** 人和车船是不是到了 flag 那头。背着走的、驾船的看离哪一头近，车要真的停在旗边。 */
    private boolean reached(SettlerEntity worker, @Nullable Entity vehicle, BlockPos flag, BlockPos other) {
        if (vehicle != null && !boat) return Haul.near(vehicle, flag);
        BlockPos at = vehicle == null ? worker.blockPosition() : vehicle.blockPosition();
        return at.distSqr(flag) < at.distSqr(other);
    }

    /** 走得过去，不用算着时间到那头。船工不走路。 */
    private boolean joined(SettlerEntity worker, ServerLevel level, BlockPos goal) {
        return !boat && Awake.joined(level, worker.blockPosition(), goal);
    }

    /** 到了一头，卸一口气；卸完了就往回走，或者这一趟就算走完。 */
    private static void discharge(SettlerEntity worker, ServerLevel level, BlockPos station, BlockPos at, Container hold) {
        var data = worker.jobData();
        Haul.unload(hold, landing(worker, level, at), HaulageRules.SPELL_KG, false);
        if (Haul.laden(hold)) return;
        if (at.equals(station)) {
            arrived(worker, level, station);
            data.putInt(TRIP, IDLE);
            return;
        }
        data.putInt(TRIP, BACK);
    }

    /** 一个来回走完了：记下运了多少、花了多久，路线旗上看得到。 */
    private static void arrived(SettlerEntity worker, ServerLevel level, BlockPos station) {
        var data = worker.jobData();
        if (!data.contains(SET_OUT)) return;
        Settlement settlement = worker.settlement();
        if (settlement != null) {
            settlement.logRun(station, new Settlement.Run(data.getDouble(KG_OUT), data.getDouble(KG_BACK), level.getGameTime() - data.getLong(SET_OUT)));
        }
        data.remove(SET_OUT);
    }

    /** 他正往 target 去时每刻调用：领着牛车让牲口跟上，或者坐上汽车开过去。返回 true 是这一刻他自己不走路。 */
    boolean leading(SettlerEntity worker, BlockPos target) {
        if (boat || worker.jobData().getInt(TRIP) == IDLE || !(worker.level() instanceof ServerLevel level) || worker.workstation() == null) {
            return false;
        }
        Entity wagon = Haul.wagon(worker, level, worker.workstation(), otherEnd(worker, level, worker.workstation()));
        return wagon instanceof Lorry lorry ? Haul.driveOn(worker, lorry, target) : wagon instanceof OxCart cart && Haul.leadOn(worker, cart);
    }

    /** 走水路从 from 到 to：人和船等够时间就到了。barge 是 null 就是自己划小船。 */
    private static Task sail(SettlerEntity worker, ServerLevel level, BlockPos from, BlockPos to, @Nullable Entity barge) {
        double distance = Math.sqrt(from.distSqr(to));
        int ticks = barge instanceof BargeEntity loaded ? RoadRules.bargeTicks(distance, Weights.kg(loaded.cargo())) : RoadRules.boatTicks(distance);
        return across(worker, level, from, to, ticks, () -> {
            if (barge instanceof BargeEntity loaded) Haul.sail(level, loaded, to);
            return arrive(worker, to);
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
        if (end == null) return waits(worker, "far_end_still"); // he waits, with what he carries
        boolean there = worker.blockPosition().distSqr(end) < worker.blockPosition().distSqr(station);
        if (!Haul.laden(worker.inventory())) {
            if (boat) {
                BargeEntity barge = Haul.barge(worker, level, station, end);
                if (barge != null && (Haul.laden(barge.cargo()) || !loads(worker, level, station).isEmpty() || reached(worker, barge, end, station))
                        && passable(worker, level, barge, station, end)) {
                    return trip(worker, level, station, end, barge, barge.cargo());
                }
            } else {
                Entity wagon = wagon(worker, level, station, end, there);
                if (wagon instanceof Container hold) return trip(worker, level, station, end, wagon, hold);
            }
        }
        return trip(worker, level, station, end, null, worker.inventory());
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
