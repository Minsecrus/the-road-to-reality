package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.List;

import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 维修工（docs/021 职业表）：守着检修牌，听见响、看见冒烟就去修。先从仓库领备件，要停机的先扳开带着它的离合器（旁边得有拉杆），
 * 换完再合上。仓里没有的备件挂出来要（{@link com.trtr.settler.Stockroom}）：管家向行商买、车夫回程捎、照订单做它的机工接着做。
 * 停着半截的活不撂下，天黑了也装完再歇。
 */
public final class FitterJob extends Profession {
    /** 扳开着的拉杆。 */
    private static final String LEVER = "lever";
    /** 试过不管用的拉杆，这一处先不再扳。 */
    private static final String TRIED = "tried";

    FitterJob() {
        super("fitter");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(UpkeepModule.BOARD.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return FitModule.isFile(stack) || Parts.feature(stack) != null;
    }

    @Override
    public int pause() {
        return 40;
    }

    @Override
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return worker.jobData().contains(LEVER);
    }

    private static boolean running(ServerLevel level, Fault fault) {
        return level.getBlockEntity(fault.at()) instanceof MechanicalBlockEntity machine && machine.speed() > 0;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || !(level.getBlockEntity(station) instanceof RepairBoardBlockEntity board)) return null;
        CompoundTag data = worker.jobData();
        List<Fault> faults = board.look();
        List<Fault> lacking = new ArrayList<>(), ready = new ArrayList<>();
        for (Fault fault : faults) (available(worker, level, new Need(fault.part(), fault.count())) ? ready : lacking).add(fault);
        board.lacking(lacking);
        List<Store> stores = worker.stores();
        settlement.stockroom().want(station, stores.isEmpty() ? null : stores.getFirst(), lacking.stream()
                .map(fault -> new com.trtr.settler.Stockroom.Want(fault.sample(), fault.count(), fault.machine())).toList());

        for (Fault fault : ready) {
            if (!board.take(fault, worker)) continue;
            boolean stop = fault.stop() && running(level, fault);
            BlockPos lever = stop && !data.contains(LEVER) ? Upkeep.lever(level, (MechanicalBlockEntity) level.getBlockEntity(fault.at()), data.getLongArray(TRIED)) : null;
            if (stop && lever == null && !data.contains(LEVER)) {
                report(worker, level, "message.trtr.fitter_cannot_stop");
                continue;
            }
            Need need = new Need(fault.part(), fault.count());
            if (!need.met(worker)) return fetch(worker, level, fault.part(), fault.count() - worker.carried(fault.part()));
            if (lever != null) {
                return new Task(lever, 20, () -> {
                    if (Upkeep.disengage(level, lever)) data.putLong(LEVER, lever.asLong());
                    else data.putLongArray(TRIED, java.util.stream.LongStream.concat(java.util.Arrays.stream(data.getLongArray(TRIED)), java.util.stream.LongStream.of(lever.asLong())).toArray());
                });
            }
            if (stop) return null; // the clutch is out: he stands by until it has run down
            return new Task(fault.at(), 100, () -> {
                fault.repair().fix(level, worker);
                board.look();
            });
        }
        if (data.contains(LEVER)) {
            BlockPos lever = BlockPos.of(data.getLong(LEVER));
            return new Task(lever, 20, () -> {
                Upkeep.pull(level, lever);
                data.remove(LEVER);
                data.remove(TRIED);
            });
        }
        if (!lacking.isEmpty()) report(worker, level, "message.trtr.fitter_no_spare");
        else if (ready.isEmpty()) settled(worker);
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }
}
