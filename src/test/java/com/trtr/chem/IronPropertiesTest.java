package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 改含渣量、含碳量时金属的量不变（docs/017）。 */
class IronPropertiesTest {
    private static final Substance FAYALITE = new Substance("test_fayalite", Formula.parse("Fe2SiO4"), 1478, Double.NaN, 0, 4.39);
    private static final Substance IRON_SULFIDE = TRTRSubstances.TROILITE;

    @Test
    void readingsFromComposition() {
        // 25 mol iron with a quarter of its weight in fayalite slag and a trace of carbon.
        Mixture metal = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 25).plus(TRTRSubstances.CARBON, 0.06);
        Mixture bloom = IronProperties.withSlagPercent(metal.plus(FAYALITE, 1), 25);
        assertEquals(25.0, IronProperties.slagPercent(bloom), 1e-6);
        assertEquals(25.0, IronProperties.ironMol(bloom), 1e-9, "iron locked in the slag is not metal");
        assertEquals(0.0516, IronProperties.carbonPercent(bloom), 1e-3);
        Mixture cleaner = IronProperties.withSlagPercent(bloom, 1.5);
        assertEquals(1.5, IronProperties.slagPercent(cleaner), 1e-6);
        assertEquals(25.0, IronProperties.ironMol(cleaner), 1e-9, "expelling slag keeps the metal");
        Mixture steel = IronProperties.withCarbonPercent(cleaner, 0.8);
        assertEquals(0.8, IronProperties.carbonPercent(steel), 1e-6);
        assertEquals(0.05, IronProperties.carbonPercent(IronProperties.withCarbonPercent(steel, 0.05)), 1e-6);
        assertTrue(IronProperties.isSlag(FAYALITE));
        assertFalse(IronProperties.isSlag(TRTRSubstances.IRON));
        Mixture sulfurous = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 99).plus(IRON_SULFIDE, 1);
        assertEquals(100 * Element.S.atomicMass() / (100 * Element.FE.atomicMass() + Element.S.atomicMass()),
                IronProperties.metalWeightPercent(sulfurous, Element.S), 1e-6, "alloys are reckoned by weight");
    }
}
