package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 坩埚里插入青铜反应之后的次序，和砷从矿石到铜里的账（docs/012 第六节）。 */
class BronzeSmeltingTest {
    private static ReactionRegistry savedReactions;

    /** 与 BronzeModule.init 相同的接线；测完恢复，免得影响别的坩埚测试。 */
    @BeforeAll
    static void wire() {
        savedReactions = Crucible.reactions();
        Crucible.setReactions(BronzeSmelting.crucibleRegistry(TRTRReactions.crucibleRegistry()));
        Crucible.registerMetalPhase(BronzeSubstances.COPPER_ARSENIDE);
        Crucible.setLiquidus(CopperAlloy::liquidus);
    }

    @AfterAll
    static void unwire() {
        Crucible.setReactions(savedReactions);
        Crucible.setLiquidus(MaterialProperties::copperLiquidus);
    }

    /** 铜比锡先夺炭：炭不够时锡留在渣里，铜先出来。 */
    @Test
    void copperOxideTakesTheCarbonBeforeTin() {
        Crucible crucible = new Crucible();
        crucible.add(Mixture.of(293, TRTRSubstances.COPPER_OXIDE, 20));
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(Mixture.of(293, TRTRSubstances.CARBON, 10));
        crucible.step(1400, false);
        assertEquals(20.0, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-9);
        assertFalse(crucible.metal().contains(TRTRSubstances.TIN));
        assertEquals(5.0, crucible.slag().amountOf(BronzeSubstances.CASSITERITE), 1e-9);
    }

    /** 焙烧时一部分砷随烟走，其余经还原留在铜里；铜一点不少。 */
    @Test
    void arsenicIsAccountedForFromTheOreToTheCopper() {
        Mixture ore = BronzeSmelting.tennantiteOre();
        Mixture calcine = BronzeSmelting.roast(ore, 950);
        double fume = 2 * BronzeSmelting.arsenicFume(ore, 950);
        assertTrue(fume > 0);
        assertEquals(Atoms.of(ore).get(Element.AS), Atoms.of(calcine).get(Element.AS) + fume, 1e-9);
        assertEquals(0, BronzeSmelting.arsenicFume(calcine, 950), 1e-12, "a roasted charge no longer fumes");

        Crucible crucible = new Crucible();
        crucible.add(calcine);
        crucible.add(Mixture.of(293, TRTRSubstances.CARBON, 10));
        crucible.step(1400, false);
        Atoms metal = Atoms.of(crucible.metal());
        assertEquals(Atoms.of(calcine).get(Element.AS), metal.get(Element.AS), 1e-9);
        assertEquals(Atoms.of(ore).get(Element.CU), metal.get(Element.CU), 1e-9);
    }
}
