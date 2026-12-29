package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** docs/012、017 的铜基公式。 */
class MaterialPropertiesTest {

    private static Mixture copper(double iron, double sulfide) {
        return Mixture.of(293, TRTRSubstances.COPPER, 100 - iron - 3 * sulfide)
                .plus(TRTRSubstances.IRON, iron)
                .plus(TRTRSubstances.CHALCOCITE, sulfide); // each Cu2S is three atoms, one of them sulfur
    }

    @Test
    void pureCopperHardensFromThreeToFour() {
        Mixture pure = copper(0, 0);
        assertEquals(3.0, MaterialProperties.copperHardness(pure, 0), 1e-9);
        assertEquals(5, MaterialProperties.copperWorkLimit(pure));
        assertEquals(4.0, MaterialProperties.copperHardness(pure, 5), 1e-9);
        assertEquals(180, MaterialProperties.copperDurability(pure, 1.0));
        assertEquals(144, MaterialProperties.copperDurability(pure, 0.8));
        assertEquals(1.0F, MaterialProperties.copperSpeedFactor(pure, 5), 1e-6);
        assertEquals("bright", MaterialProperties.copperAppearance(pure));
        assertTrue(MaterialProperties.isIngotGrade(pure));
    }

    @Test
    void ironHardensButEmbrittlesAndLimitsWorking() {
        Mixture crude = copper(4, 0);
        assertEquals(4.0, MaterialProperties.atomPercent(crude, Element.FE), 1e-9);
        assertEquals(3.32, MaterialProperties.copperHardness(crude, 0), 1e-9);
        assertEquals(3, MaterialProperties.copperWorkLimit(crude));
        assertEquals(0.76, MaterialProperties.copperToughness(crude), 1e-9);
        assertEquals("brittle", MaterialProperties.copperAppearance(crude));
        assertFalse(MaterialProperties.isIngotGrade(crude));
        assertEquals(3.4, MaterialProperties.copperHardness(copper(10, 0), 0), 1e-9, "iron contribution caps at 0.4");
    }

    @Test
    void sulfurIsWorseThanIron() {
        Mixture sulfurous = copper(0, 1); // 1 atom-% sulfur
        assertEquals(1.0, MaterialProperties.atomPercent(sulfurous, Element.S), 1e-9);
        assertEquals(3, MaterialProperties.copperWorkLimit(sulfurous));
        assertEquals(0.75, MaterialProperties.copperToughness(sulfurous), 1e-9);
        assertEquals("sulfur", MaterialProperties.copperAppearance(sulfurous));
        assertEquals(0.15, MaterialProperties.copperToughness(copper(0, 10)), 1e-9, "toughness floor");
    }

    @Test
    void liquidusRisesSlowlyThenSteeply() {
        assertEquals(1358, MaterialProperties.copperLiquidus(copper(0, 0)), 1e-9);
        assertEquals(1367, MaterialProperties.copperLiquidus(copper(3, 0)), 1e-9);
        assertEquals(1417, MaterialProperties.copperLiquidus(copper(5, 0)), 1e-9);
    }
}
