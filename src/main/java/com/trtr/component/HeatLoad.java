package com.trtr.component;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import net.minecraft.world.item.ItemStack;

/**
 * 炉子里的一件件东西要吃多少热：按成分算；没有成分的（木头、机器）按重量当石英砂，每千克每度约 820 J。
 * 泥坯另有一份水要赶：晾干的坯里还剩百分之几，黏土里结合着的到六百摄氏度才走完（高岭石每千克七百多千焦，泥里有四五成），
 * 合每千克 {@value #CLAY_WATER_J_PER_KG} J，摊在烧到陶的那七百多度里。
 */
public final class HeatLoad {
    /** 这一叠东西，当成一份料交给 {@code process.FurnaceModel}。 */
    public static Mixture of(ItemStack stack) {
        if (stack.isEmpty()) return Mixture.empty(Heat.AMBIENT_K);
        if (stack.is(com.trtr.TRTRItems.CRUCIBLE.get()) && !com.trtr.item.CrucibleItem.isEmpty(stack)) {
            Mixture pot = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA,
                    Weights.kg(stack) * 1000 / TRTRSubstances.SILICA.molarMass());
            return pot.plusAll(com.trtr.item.CrucibleItem.stateOf(stack, 0, Heat.AMBIENT_K).contents());
        }
        Mixture made = Compositions.of(stack);
        if (!made.isEmpty()) return made.scaled(stack.getCount());
        double kg = Weights.kg(stack);
        if (com.trtr.crafting.KilnWares.unfired(stack)) kg *= 1 + CLAY_WATER_J_PER_KG / CLAY_RISE_K / SILICA_J_PER_KG_K;
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, kg * 1000 / TRTRSubstances.SILICA.molarMass());
    }

    private static final double CLAY_WATER_J_PER_KG = 4.5e5, CLAY_RISE_K = 750, SILICA_J_PER_KG_K = 820;

    public static Mixture of(Iterable<ItemStack> stacks) {
        Mixture all = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : stacks) all = all.plusAll(of(stack));
        return all;
    }

    private HeatLoad() {}
}
