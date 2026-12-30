package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** docs/012 第六节的青铜表与 docs/017 的铜基公式、材料族数值。 */
class CopperAlloyTest {
    private static Mixture copperWith(Substance alloying, double percent) {
        return Mixture.of(293, TRTRSubstances.COPPER, 100.0 - percent).plus(alloying, percent);
    }

    private static Mixture bronze(double tinPercent) {
        return copperWith(TRTRSubstances.TIN, tinPercent);
    }

    private static Substance zinc() {
        return new Substance("test_zinc", Formula.parse("Zn"), 693, 1180, 0xb0b8c0, 7.14);
    }

    @Test
    void withoutAlloyingElementsItIsTheCopperFormula() {
        Mixture[] samples = {
                Mixture.of(293, TRTRSubstances.COPPER, 100),
                Mixture.of(293, TRTRSubstances.COPPER, 97).plus(TRTRSubstances.IRON, 3),
                Mixture.of(293, TRTRSubstances.COPPER, 92).plus(TRTRSubstances.IRON, 8),
                Mixture.of(293, TRTRSubstances.COPPER, 97).plus(TRTRSubstances.CHALCOCITE, 1),
        };
        for (Mixture metal : samples) {
            for (int worked = 0; worked <= 5; worked++) {
                assertEquals(MaterialProperties.copperHardness(metal, worked), CopperAlloy.hardness(metal, worked), 1e-12);
                assertEquals(5.0 * MaterialProperties.copperSpeedFactor(metal, worked), CopperAlloy.speed(metal, worked), 1e-6);
            }
            assertEquals(MaterialProperties.copperWorkLimit(metal), CopperAlloy.workLimit(metal));
            assertEquals(MaterialProperties.copperToughness(metal), CopperAlloy.toughness(metal), 1e-12);
            assertEquals(MaterialProperties.copperDurability(metal, 0.8), CopperAlloy.durability(metal, 0.8));
            assertEquals(MaterialProperties.copperLiquidus(metal), CopperAlloy.liquidus(metal), 1e-12);
            assertEquals(MaterialProperties.copperAppearance(metal), CopperAlloy.appearance(metal));
        }
    }

    /** docs/017 熔点与液相线：Sn 每 1% −8 K，Zn 每 1% −4 K，As 每 1% −10 K。 */
    @Test
    void alloyingLowersTheLiquidus() {
        assertEquals(1358, CopperAlloy.liquidus(bronze(0)), 1e-9);
        assertEquals(1278, CopperAlloy.liquidus(bronze(10)), 1e-9);
        assertEquals(1238, CopperAlloy.liquidus(bronze(15)), 1e-9);
        assertEquals(1358 - 120, CopperAlloy.liquidus(Mixture.of(293, TRTRSubstances.COPPER, 70).plus(zinc(), 30)), 1e-9);
        Mixture arsenical = Mixture.of(293, TRTRSubstances.COPPER, 88).plus(BronzeSubstances.COPPER_ARSENIDE, 3);
        assertEquals(1358 - 30, CopperAlloy.liquidus(arsenical), 1e-9);
        Mixture ironBronze = Mixture.of(293, TRTRSubstances.COPPER, 88).plus(TRTRSubstances.TIN, 10).plus(TRTRSubstances.IRON, 2);
        assertEquals(1358 - 80 + 6, CopperAlloy.liquidus(ironBronze), 1e-9);
        double tinRich = CopperAlloy.liquidus(Mixture.of(293, TRTRSubstances.TIN, 10));
        assertEquals(558, tinRich, 1e-9, "the linear rule run out to pure tin");
        assertTrue(tinRich >= CopperAlloy.TIN_MELT_K, "never below the melting point of tin");
    }
}
