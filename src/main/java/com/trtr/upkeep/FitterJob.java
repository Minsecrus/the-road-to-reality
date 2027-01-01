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
import org.jetbrains.annotations.Nullable;

/**
 * 维修工（docs/021 职业表）：守着检修牌，听见响、看见冒烟就去修。先从仓库领备件，要停机的先停下来（{@link Halts}），换完再开回去。仓里没有的备件挂出来要（{@link com.trtr.settler.Stockroom}）：管家向行商买、车夫回程捎、照订单做它的机工接着做。
 * 停着半截的活不撂下，天黑了也装完再歇。
 */
public final class FitterJob extends Profession {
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
        return Halts.any(worker.jobData());
    }

    /** 修它之前得先停下来、此刻还转着的机器；不用停、已经停了的是 null。 */
    @Nullable
    private static MechanicalBlockEntity turning(ServerLevel level, Fault fault) {
        return fault.stop() && level.getBlockEntity(fault.at()) instanceof MechanicalBlockEntity machine && machine.speed() > 0 ? machine : null;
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
        // An empty oil can in the store is not a can to buy: what it lacks is oil.
        settlement.stockroom().want(station, stores.isEmpty() ? null : stores.getFirst(), lacking.stream()
                .filter(fault -> fault.part().test(fault.sample()) || !available(worker, level, new Need(stack -> stack.is(fault.sample().getItem()), 1)))
                .map(fault -> new com.trtr.settler.Stockroom.Want(fault.sample(), fault.count(), fault.machine())).toList());

        for (Fault fault : ready) {
            if (!board.take(fault, worker)) continue;
            MechanicalBlockEntity turning = turning(level, fault);
            BlockPos halt = turning != null && Halts.driven(turning) ? Halts.next(level, turning, data) : null;
            if (turning != null && Halts.driven(turning) && halt == null) {
                board.cannotStop(fault);
                report(worker, level, "message.trtr.fitter_cannot_stop");
                continue;
            }
            Need need = new Need(fault.part(), fault.count());
            if (!need.met(worker)) return fetch(worker, level, fault.part(), fault.count() - worker.carried(fault.part()));
            if (halt != null) return new Task(halt, 20, () -> Halts.stop(level, halt, data));
            if (turning != null) return null; // nothing drives it any more: he stands by until it has run down
            return new Task(fault.at(), 100, () -> {
                fault.repair().fix(level, worker);
                board.look();
            });
        }
        BlockPos shut = Halts.last(data);
        if (shut != null) {
            return new Task(shut, 20, () -> {
                if (!Halts.start(level, data)) report(worker, level, "message.trtr.fitter_cannot_start");
            });
        }
        if (!lacking.isEmpty()) report(worker, level, "message.trtr.fitter_no_spare");
        else if (ready.isEmpty()) settled(worker);
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }
}
