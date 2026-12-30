package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.IronProperties.Treatment;
import org.junit.jupiter.api.Test;

/** docs/017 铁基硬度与韧性、工具数值；docs/013 淬火介质与回火色两张表。 */
class IronPropertiesTest {
    private static final Substance FAYALITE = new Substance("test_fayalite", Formula.parse("Fe2SiO4"), 1478, Double.NaN, 0, 4.39);
    private static final Substance IRON_SULFIDE = TRTRSubstances.TROILITE;

    @Test
    void phosphorusColdShortness() {
        assertEquals(1.0, IronProperties.toughness(Treatment.NONE, 0, 0.4, 0, 0, 0.05, false, false), 1e-9, "harmless when warm");
        assertEquals(0.4, IronProperties.toughness(Treatment.NONE, 0, 0.4, 0, 0, 0.05, true, false), 1e-9, "bog iron in the snow");
        assertEquals(1.0, IronProperties.toughness(Treatment.NONE, 0, 0.1, 0, 0, 0.05, true, false), 1e-9, "0.1% is tolerated");
        assertEquals(0.06, IronProperties.coldBreakChance(0.4), 1e-9, "a tenth of 1 - toughness per use");
        assertEquals(0.0, IronProperties.coldBreakChance(1.0), 1e-9);
    }

    @Test
    void sulfurHotShortnessAndManganese() {
        assertEquals(1.0, IronProperties.toughness(Treatment.NONE, 0, 0, 0.2, 0, 0.05, false, false), 1e-9, "fine when cold");
        assertEquals(0.4, IronProperties.toughness(Treatment.NONE, 0, 0, 0.2, 0, 0.05, false, true), 1e-9);
        assertEquals(0.6, IronProperties.hotShortness(0.2, 0), 1e-9, "chance to crack per blow");
        assertEquals(0.0, IronProperties.hotShortness(0.05, 0), 1e-9);
        assertEquals(0.0, IronProperties.hotShortness(0.1, 1.0), 1e-9, "1% Mn cancels 0.05% S");
        assertEquals(0.2, IronProperties.hotShortness(0.15, 1.0), 1e-9);
        assertEquals(1.0, IronProperties.hotShortness(5, 0), 1e-9);
    }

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
        assertEquals(100.0 / 101.0, IronProperties.metalAtomPercent(sulfurous, Element.S), 1e-9);
    }
}
