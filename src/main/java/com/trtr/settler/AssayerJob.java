package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.knowledge.AssayReport;
import com.trtr.knowledge.AssaySlipItem;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.KnowledgeModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 化验员（docs/021 职业表；docs/022 化验台）：工位是一张化验台。把仓库里带成分、还没化验过的物料一叠一叠取来，
 * 每叠用一份化验试剂，标记这一叠（此后它的提示直接显示成分数字），化验单和物料一起交回仓库。
 * 做的事和 {@code AssayBenchBlock.assay} 相同，只是不往谁的笔记本里记。没有试剂不干活。
 * "带徒弟"的凭据：主人背包里有过化验单。
 */
public final class AssayerJob extends Profession {
    private static final Predicate<ItemStack> REAGENT = stack -> stack.is(KnowledgeModule.ASSAY_REAGENT.get());
    /** 值得化验的：自带成分组件（矿、精矿、锭、渣……）而且还没化验过。 */
    private static final Predicate<ItemStack> SAMPLE = stack -> stack.has(TRTRComponents.COMPOSITION.get())
            && !Descriptor.assayed(stack) && !stack.is(KnowledgeModule.ASSAY_SLIP.get());

    AssayerJob() {
        super("assayer", 5);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(KnowledgeModule.ASSAY_BENCH.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(KnowledgeModule.ASSAY_SLIP.get());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        if (worker.carried(SAMPLE) > 0) {
            if (worker.carried(REAGENT) > 0) return new Task(station, 40, () -> assay(worker));
            Task reagent = fetch(worker, level, REAGENT, 1);
            return reagent != null ? reagent : deposit(worker, level, stack -> false);
        }
        if (worker.carried(REAGENT.negate()) > 0) {
            Task deposit = deposit(worker, level, REAGENT);
            if (deposit != null) return deposit;
        }
        boolean reagent = worker.carried(REAGENT) > 0 || Store.count(level, settlement, REAGENT) > 0;
        BlockPos flag = Store.nearestFlag(settlement, worker.blockPosition());
        if (reagent && flag != null && Store.count(level, settlement, SAMPLE) > 0) {
            // One stack at a time: the whole stack is marked for one dose of reagent.
            return new Task(flag, 20, () -> worker.carry(Store.takeStack(level, settlement, SAMPLE)));
        }
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }

    private static void assay(SettlerEntity worker) {
        ItemStack sample = worker.findCarried(SAMPLE);
        ItemStack reagent = worker.findCarried(REAGENT);
        Mixture mixture = Compositions.of(sample);
        if (sample.isEmpty() || reagent.isEmpty() || mixture.isEmpty()) return;
        reagent.shrink(1);
        sample.set(KnowledgeModule.ASSAY.get(), true);
        worker.carry(AssaySlipItem.of(new AssayReport(sample.getDescriptionId(), Composition.of(mixture))));
    }
}
