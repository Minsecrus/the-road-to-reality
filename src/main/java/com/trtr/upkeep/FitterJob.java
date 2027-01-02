package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.fit.FitModule;
import com.trtr.power.Journal;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.settler.Hands;
import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Stockroom;
import com.trtr.settler.Store;
import com.trtr.upkeep.Fault.Spare;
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
        return FitModule.isFile(stack) || stack.is(Journal.SHELLS) || stack.is(com.trtr.engine.EngineModule.PISTON.get());
    }

    @Override
    public int pause() {
        return 40;
    }

    @Override
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return Halts.any(worker.jobData());
    }

    private static Need need(Spare spare) {
        return new Need(spare.part(), spare.count());
    }

    /** 修它之前得先停下来、此刻还转着的机器；不用停、已经停了的是 null。 */
    @Nullable
    private static MechanicalBlockEntity turning(ServerLevel level, Fault fault) {
        return fault.first() == Fault.First.STOP && level.getBlockEntity(fault.at()) instanceof MechanicalBlockEntity machine ? machine : null;
    }

    /** 他此刻动得了手、停得了机的。还烧着的锅炉、还有料的炉子不归他停；转得好好的，不为一点小毛病专门停一次。 */
    private static boolean approachable(ServerLevel level, Fault fault, CompoundTag data) {
        if (fault.first() == Fault.First.NOTHING) return true;
        MechanicalBlockEntity machine = turning(level, fault);
        return machine != null && (!fault.waits() || Halts.any(data) && !Halts.driven(machine));
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || !(level.getBlockEntity(station) instanceof RepairBoardBlockEntity board)) return null;
        CompoundTag data = worker.jobData();
        List<Fault> faults = board.look();
        List<Fault> ready = new ArrayList<>();
        Map<Fault, Spare> lacking = new LinkedHashMap<>();
        for (Fault fault : faults) {
            if (fault.repair() == null) continue;
            Spare missing = fault.spares().stream().filter(spare -> !available(worker, level, need(spare))).findFirst().orElse(null);
            if (missing == null) ready.add(fault);
            else lacking.put(fault, missing); // what can wait is sent for all the same: it will be there when the machine next stands
        }
        board.lacking(lacking);
        List<Store> stores = worker.stores();
        List<Stockroom.Want> wants = new ArrayList<>();
        for (Fault fault : lacking.keySet()) {
            for (Spare spare : fault.spares()) {
                // Two machines may want the same hammer, but never the same shell.
                boolean tool = spare.sample().isDamageableItem() && wants.stream().anyMatch(want -> want.sample().is(spare.sample().getItem()));
                if (!tool && !available(worker, level, need(spare))) wants.add(new Stockroom.Want(spare.sample(), spare.count(), fault.machine()));
            }
        }
        settlement.stockroom().want(station, stores.isEmpty() ? null : stores.getFirst(), wants);

        for (Fault fault : ready) {
            if (!approachable(level, fault, data) || !board.take(fault, worker)) continue;
            MechanicalBlockEntity turning = turning(level, fault);
            if (turning != null && Halts.driven(turning) && Halts.settling(level, data)) return null; // he has just thrown the clutch: let it take effect
            BlockPos halt = turning != null && Halts.driven(turning) ? Halts.next(level, turning, data) : null;
            if (turning != null && Halts.driven(turning) && halt == null) {
                board.cannotStop(fault);
                report(worker, level, "message.trtr.fitter_cannot_stop");
                continue;
            }
            Need[] needs = fault.spares().stream().map(FitterJob::need).toArray(Need[]::new);
            Task fetch = equip(worker, level, stack -> fault.spares().stream().anyMatch(spare -> spare.part().test(stack)), needs);
            if (fetch != null) return fetch;
            if (halt != null) return new Task(halt, 20, () -> Halts.stop(level, halt, data));
            if (turning != null) return null; // nothing drives it any more: he stands by until it has run down
            return new Task(fault.at(), fault.ticks(), () -> {
                fault.repair().by(Hands.mender(worker, level));
                board.look();
            });
        }
        BlockPos shut = Halts.last(data);
        if (shut != null) {
            return new Task(shut, 20, () -> {
                if (!Halts.start(level, data)) report(worker, level, "message.trtr.fitter_cannot_start");
            });
        }
        if (lacking.keySet().stream().anyMatch(fault -> fault.urgency() != Fault.Urgency.SOON)) report(worker, level, "message.trtr.fitter_no_spare");
        else if (ready.isEmpty()) settled(worker);
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }
}
