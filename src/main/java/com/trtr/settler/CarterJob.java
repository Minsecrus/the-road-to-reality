package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.trtr.mineworks.MineWorksModule;
import com.trtr.process.RoadRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * 车夫与船工（docs/021 职业表"路线旗：在两个仓库之间运货"）。工位是一面连好线的路线旗（{@link RouteFlagBlock}）：
 * 他把这面旗旁边 {@value #REACH} 格内容器（箱、桶、筐、独轮车）里的东西装上，运到另一面旗旁边的容器里卸下；
 * 那一头要是在聚落的仓库旗范围里，就直接入公共仓库。一趟最多带一身（九叠）。
 *
 * <ul>
 * <li>车夫（陆路）：平时真的走过去。居民在路面上走得快（夯土 ×1.15、碎石 ×1.3、石板 ×1.5，见
 * {@link RoadRules}），所以修路就是缩短一趟的时间；{@link #tripTicks} 给出按沿途路面算的一趟刻数。</li>
 * <li>船工（水路）：两头都是码头（旗旁有立在水边的系船柱）时这条线走水路。他不寻路：装好货等够一趟船的时间
 * （{@link RoadRules#boatTicks}），人和货就到了另一头；空船回来也一样。水路可以比陆路远得多。</li>
 * </ul>
 * "带徒弟"：主人亲手连过一条路线（两头都自己走到过）。
 */
public class CarterJob extends Profession {
    public static final int REACH = 2;
    private final boolean boat;

    CarterJob(String id, boolean boat) {
        super(id, 4);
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
        return end != null && level.isLoaded(end) && level.getBlockState(end).is(SettlerModule.ROUTE_FLAG.get()) ? end : null;
    }

    // ---- 商队：没连线的路线旗立在集市摊位旁，就是通往邻近聚落的商路（docs/021 邻近聚落"派车夫、船工定期贸易"）

    /** 一趟商队最多走这么久（游戏刻），再远也按这个算。 */
    public static final int MAX_CARAVAN_TICKS = 12000;
    private static final String RETURNING = "returning";

    private static boolean byStall(ServerLevel level, BlockPos flag) {
        return Work.nearest(level, flag, 3, 1, flag, (pos, state) -> state.is(SettlerModule.MARKET_STALL.get())) != null;
    }

    /** 到邻近聚落往返一趟的刻数：陆路按本聚落道路的质量折算速度，有码头走水路，有铁路再减半。 */
    public static int caravanTicks(ServerLevel level, Settlement settlement) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null) return 0;
        double distance = Math.sqrt(settlement.center().distSqr(neighbour.pos()));
        Facilities.Survey survey = Facilities.recent(level, settlement);
        int oneWay = survey.dock() ? RoadRules.boatTicks(distance)
                : RoadRules.tripTicks(distance, 1 + (RoadRules.Surface.PAVED.speed() - 1) * survey.roadQuality());
        if (Facilities.railLink(level, settlement)) oneWay = (int) (oneWay * RoadRules.RAIL_TIME_FACTOR);
        return Math.min(MAX_CARAVAN_TICKS, 2 * oneWay);
    }

    @Nullable
    private Task caravan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || settlement.neighbour() == null || !byStall(level, station)) return null;
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (worker.jobData().getBoolean(RETURNING)) {
            return new Task(station, 20, () -> {
                for (int slot = 0; slot < worker.inventory().getContainerSize(); slot++) {
                    worker.inventory().setItem(slot, Store.insert(level, settlement, worker.inventory().getItem(slot)));
                }
                net.minecraft.world.Containers.dropContents(level, station, worker.inventory());
                worker.jobData().putBoolean(RETURNING, false);
            });
        }
        if (worker.carriedCount() > 0) {
            // Out and back in one go: he is away for the length of the round trip, then stands here with the return load.
            return new Task(station, Math.max(20, caravanTicks(level, settlement)), () -> {
                Trading.caravan(level, settlement, worker);
                worker.jobData().putBoolean(RETURNING, true);
            });
        }
        // Exports: whatever stands by the flag, except the neighbour's own goods (they have just come from there).
        String theirs = neighbour.good();
        java.util.function.Predicate<ItemStack> export = stack -> !Store.id(stack).equals(theirs);
        for (IItemHandler handler : containers(level, station)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack present = handler.getStackInSlot(slot);
                if (!present.isEmpty() && export.test(present)) {
                    return new Task(station, 20, () -> load(worker, level, station, export));
                }
            }
        }
        return null;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        BlockPos end = otherEnd(worker, level, station);
        if (end == null) return caravan(worker, level, station);
        int sail = RoadRules.boatTicks(Math.sqrt(station.distSqr(end)));
        if (worker.carriedCount() > 0) {
            // 船工先真的走到码头旗再开船（docs/021"船工不寻路"已补）：Task 的位置是旗，WorkGoal 会带他走过去。
            return boat ? new Task(station, sail, () -> {
                arrive(worker, end);
                unload(worker, level, end);
            }) : new Task(end, 20, () -> unload(worker, level, end));
        }
        if (boat && worker.blockPosition().distSqr(end) < worker.blockPosition().distSqr(station)) {
            return new Task(end, sail, () -> arrive(worker, station)); // the empty boat comes back from the far dock
        }
        if (!anything(containers(level, station))) return null;
        return new Task(station, 20, () -> load(worker, level, station, stack -> true));
    }

    private static void arrive(SettlerEntity worker, BlockPos flag) {
        worker.getNavigation().stop();
        worker.teleportTo(flag.getX() + 0.5, flag.getY(), flag.getZ() + 0.5);
    }

    private static void load(SettlerEntity worker, ServerLevel level, BlockPos station, java.util.function.Predicate<ItemStack> what) {
        for (IItemHandler handler : containers(level, station)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack present = handler.getStackInSlot(slot);
                if (present.isEmpty() || !what.test(present) || !worker.inventory().canAddItem(present)) continue;
                ItemStack taken = handler.extractItem(slot, present.getCount(), false);
                ItemStack rest = worker.inventory().addItem(taken);
                if (!rest.isEmpty()) handler.insertItem(slot, rest, false);
            }
        }
    }

    private static void unload(SettlerEntity worker, ServerLevel level, BlockPos end) {
        Settlement settlement = worker.settlement();
        BlockPos storage = settlement == null ? null : Store.nearestFlag(settlement, end);
        boolean communal = storage != null && Math.abs(storage.getX() - end.getX()) <= Store.RADIUS
                && Math.abs(storage.getZ() - end.getZ()) <= Store.RADIUS && Math.abs(storage.getY() - end.getY()) <= 2;
        List<IItemHandler> handlers = containers(level, end);
        for (int slot = 0; slot < worker.inventory().getContainerSize(); slot++) {
            ItemStack rest = worker.inventory().getItem(slot);
            if (rest.isEmpty()) continue;
            if (communal) {
                rest = Store.insert(level, settlement, rest);
            } else {
                for (IItemHandler handler : handlers) {
                    if (rest.isEmpty()) break;
                    rest = ItemHandlerHelper.insertItemStacked(handler, rest, false);
                }
            }
            worker.inventory().setItem(slot, rest);
        }
        // Whatever does not fit is set down by the flag rather than carried back and forth for ever.
        net.minecraft.world.Containers.dropContents(level, end, worker.inventory());
    }
}
