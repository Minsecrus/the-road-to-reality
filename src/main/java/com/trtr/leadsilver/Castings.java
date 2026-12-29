package com.trtr.leadsilver;

import com.trtr.chem.LeadAlloys;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import net.minecraft.world.item.ItemStack;

/** 一份金属液凝成的物品：按成分分成铅锭、粗铅、焊料、银锭、锌锭、黄铜锭、熔析饼。 */
public final class Castings {
    /** 不归本模块管的金属液返回 null（交还给坩埚炉原有的规则）。 */
    public static ItemStack ingot(Mixture poured) {
        boolean whole = Math.abs(poured.totalMoles() - Compositions.INGOT_MOL) < 1e-6;
        return switch (LeadAlloys.classify(poured)) {
            case LEAD -> whole ? new ItemStack(LeadSilverModule.LEAD_INGOT.get())
                    : Compositions.with(LeadSilverModule.CRUDE_LEAD.get(), poured);
            case CRUDE_LEAD -> Compositions.with(LeadSilverModule.CRUDE_LEAD.get(), poured);
            case SOLDER -> Compositions.with(LeadSilverModule.SOLDER.get(), poured);
            case SILVER -> whole ? new ItemStack(LeadSilverModule.SILVER_INGOT.get())
                    : Compositions.with(LeadSilverModule.SILVER_BUTTON.get(), poured);
            case ZINC -> whole ? new ItemStack(LeadSilverModule.ZINC_INGOT.get())
                    : Compositions.with(LeadSilverModule.ZINC_INGOT.get(), poured);
            case BRASS -> Compositions.with(LeadSilverModule.BRASS_INGOT.get(), poured);
            case LIQUATION_CAKE -> Compositions.with(LeadSilverModule.LIQUATION_CAKE.get(), poured);
            case OTHER -> null;
        };
    }

    private Castings() {}
}
