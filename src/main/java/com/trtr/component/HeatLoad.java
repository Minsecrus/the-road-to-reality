package com.trtr.component;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import net.minecraft.world.item.ItemStack;

/** 炉子里的一件件东西要吃多少热：按成分算；没有成分的（木头、机器）按重量当石英砂，每千克每度约 820 J。 */
public final class HeatLoad {
    /** 这一叠东西，当成一份料交给 {@code process.FurnaceModel}。 */
    public static Mixture of(ItemStack stack) {
        if (stack.isEmpty()) return Mixture.empty(Heat.AMBIENT_K);
        Mixture made = Compositions.of(stack);
        return made.isEmpty() ? Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA,
                Weights.kg(stack) * 1000 / TRTRSubstances.SILICA.molarMass()) : made.scaled(stack.getCount());
    }

    public static Mixture of(Iterable<ItemStack> stacks) {
        Mixture all = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : stacks) all = all.plusAll(of(stack));
        return all;
    }

    private HeatLoad() {}
}
