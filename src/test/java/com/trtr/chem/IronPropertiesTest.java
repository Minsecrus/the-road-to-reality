package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.IronProperties.Family;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import org.junit.jupiter.api.Test;

/** docs/017 铁基硬度与韧性、工具数值；docs/013 淬火介质与回火色两张表。 */
class IronPropertiesTest {
    private static final Substance FAYALITE = new Substance("test_fayalite", Formula.parse("Fe2SiO4"), 1478, Double.NaN, 0, 4.39);
    private static final Substance IRON_SULFIDE = TRTRSubstances.TROILITE;

    private static Treatment quenched(Quench quench, Temper temper) {
        return new Treatment(quench, (int) temper.fromK());
    }

    @Test
    void hardnessTableOfDoc017() {
        assertEquals(4.5, IronProperties.hardness(0.05, Treatment.NONE, 0), 0.06, "wrought iron as forged");
        assertEquals(5.0, IronProperties.hardness(0.05, Treatment.NONE, 5), 0.06, "wrought iron fully cold-worked");
        assertEquals(5.0, IronProperties.hardness(0.05, Treatment.NONE, 9), 0.06, "cold work is capped at five");
        assertEquals(6.0, IronProperties.hardness(0.5, quenched(Quench.WATER, Temper.PURPLE), 0), 0.11, "case-hardened surface");
        assertEquals(5.3, IronProperties.hardness(0.8, Treatment.NONE, 0), 1e-9, "tool steel annealed");
        assertEquals(7.5, IronProperties.hardness(0.8, quenched(Quench.WATER, Temper.NONE), 0), 1e-9, "tool steel water-quenched");
        assertEquals(7.1, IronProperties.hardness(0.8, quenched(Quench.WATER, Temper.PURPLE), 0), 0.05, "purple temper");
        assertEquals(6.9, IronProperties.hardness(0.8, quenched(Quench.WATER, Temper.BLUE), 0), 0.05, "blue temper");
        assertEquals(7.5, IronProperties.quenchedHardness(1.2), 1e-9, "quenched hardness is capped above 0.8% C");
        assertEquals(5.7, IronProperties.annealedHardness(4.0), 1e-9, "annealed term is capped at 1.2% C");
        assertEquals(5.3, IronProperties.hardness(0.8, Treatment.NONE, 5), 1e-9, "cold work does nothing for steel");
    }

    @Test
    void quenchMediaTable() {
        double annealed = IronProperties.annealedHardness(0.8);
        double full = 7.5 - annealed;
        assertEquals(annealed, IronProperties.hardness(0.8, new Treatment(Quench.AIR, 0), 0), 1e-9, "air cooling normalises");
        assertEquals(annealed + 0.85 * full, IronProperties.hardness(0.8, quenched(Quench.OIL, Temper.NONE), 0), 1e-9);
        assertEquals(annealed + 1.00 * full, IronProperties.hardness(0.8, quenched(Quench.WATER, Temper.NONE), 0), 1e-9);
        assertEquals(annealed + 1.05 * full, IronProperties.hardness(0.8, quenched(Quench.BRINE, Temper.NONE), 0), 1e-9);
        assertEquals(0.0, Quench.WATER.crackChance(0.9), 1e-9, "no cracking up to 0.9% C");
        assertEquals(0.25, Quench.WATER.crackChance(1.0), 1e-9);
        assertEquals(0.50, Quench.BRINE.crackChance(1.0), 1e-9, "brine doubles the risk");
        assertEquals(0.0, Quench.OIL.crackChance(1.2), 1e-9, "oil does not crack");
        assertEquals(0.0, Quench.AIR.crackChance(1.2), 1e-9);
    }

    @Test
    void temperColourTable() {
        Object[][] rows = {
                {Temper.NONE, 400.0, 1.00, 0.3}, {Temper.PALE_YELLOW, 480.0, 0.95, 0.5}, {Temper.BROWN, 510.0, 0.88, 0.7},
                {Temper.PURPLE, 550.0, 0.80, 0.85}, {Temper.BLUE, 570.0, 0.72, 1.0}, {Temper.GREY, 620.0, 0.55, 1.0}};
        for (Object[] row : rows) {
            Temper temper = Temper.of((double) row[1]);
            assertEquals(row[0], temper, "colour at " + row[1] + " K");
            assertEquals((double) row[2], temper.retention(), 1e-9);
            assertEquals((double) row[3], temper.toughness(), 1e-9);
        }
        assertEquals(Temper.PALE_YELLOW, Temper.of(509));
        assertEquals(Temper.PURPLE, Temper.of(569));
        assertEquals(Temper.BLUE, Temper.of(619));
        assertEquals(Temper.GREY, Temper.of(900));
        // The treatment remembers the hottest it has been since the quench, and only while hardened.
        Treatment treatment = new Treatment(Quench.WATER, 0).heatedTo(555).heatedTo(500);
        assertEquals(Temper.PURPLE, treatment.temper());
        assertEquals(Temper.NONE, Treatment.NONE.heatedTo(555).temper());
        assertEquals(0.85, IronProperties.temperToughness(treatment), 1e-9);
        assertEquals(1.0, IronProperties.temperToughness(Treatment.NONE), 1e-9);
    }

    @Test
    void toughnessFormula() {
        assertEquals(1.0, IronProperties.toughness(Treatment.NONE, 0, 0, 0, 0, 0.05, false, false), 1e-9);
        assertEquals(0.5, IronProperties.toughness(Treatment.NONE, 25, 0, 0, 0, 0.05, false, false), 1e-9, "a raw bloom");
        assertEquals(0.96, IronProperties.toughness(Treatment.NONE, 2, 0, 0, 0, 0.05, false, false), 1e-9, "bar-grade slag");
        assertEquals(0.3, IronProperties.toughness(quenched(Quench.WATER, Temper.NONE), 0, 0, 0, 0, 0.8, false, false), 1e-9);
        assertEquals(0.85, IronProperties.toughness(quenched(Quench.WATER, Temper.PURPLE), 0, 0, 0, 0, 0.8, false, false), 1e-9);
        assertEquals(0.94, IronProperties.toughness(Treatment.NONE, 0, 0, 0, 0, 1.2, false, false), 1e-9, "carbon above 1%");
    }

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
    void toolNumbersByFamily() {
        assertEquals(Family.WROUGHT_IRON, Family.of(0.05));
        assertEquals(Family.STEEL, Family.of(0.3));
        assertEquals(350, IronProperties.durability(Family.WROUGHT_IRON, 1.0, 1.0));
        assertEquals(700, IronProperties.durability(Family.STEEL, 1.0, 1.0));
        assertEquals(595, IronProperties.durability(Family.STEEL, 0.85, 1.0), "purple-tempered pickaxe");
        assertEquals(280, IronProperties.durability(Family.WROUGHT_IRON, 1.0, 0.8), "hoe and knife");
        assertEquals(210, IronProperties.durability(Family.WROUGHT_IRON, 1.0, 0.6), "saw");
        assertEquals(140, IronProperties.durability(Family.WROUGHT_IRON, 1.0, 0.4), "file");
        assertEquals(6.0, IronProperties.miningSpeed(Family.WROUGHT_IRON, 4.5), 1e-9);
        assertEquals(6.3, IronProperties.miningSpeed(Family.WROUGHT_IRON, 5.0), 1e-9);
        assertEquals(7.0, IronProperties.miningSpeed(Family.STEEL, 7.0), 1e-9);
        assertEquals(7.35, IronProperties.miningSpeed(Family.STEEL, 7.5), 1e-9);
    }

    @Test
    void fractureDescriptions() {
        assertEquals("slaggy", IronProperties.appearance(0.05, Treatment.NONE, 6, 0));
        assertEquals("fibrous", IronProperties.appearance(0.05, Treatment.NONE, 1.5, 0));
        assertEquals("coarse", IronProperties.appearance(0.05, Treatment.NONE, 1.5, 0.3));
        assertEquals("glassy", IronProperties.appearance(0.8, quenched(Quench.WATER, Temper.NONE), 0, 0));
        assertEquals("steel", IronProperties.appearance(0.8, quenched(Quench.WATER, Temper.PURPLE), 0, 0));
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
