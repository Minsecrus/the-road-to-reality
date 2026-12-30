package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Mixture;
import com.trtr.multiblock.Cell;
import org.junit.jupiter.api.Test;

/** 冷铁料进转炉（docs/014 炼钢 冷料重熔）的参考值。 */
class ColdChargeTest {
    @Test
    void aLumpOfCokeMeltsTwoAndAHalfPigs() {
        assertEquals(2.46, ColdCharge.ironPerCarbon(), 0.01, "mol of iron melted per mol of coke carbon");
        // one second of blast on a hundred ingots: 1.638 mol O2 burns 1.638 mol C and melts about 4 mol of iron
        double oxygen = 1000 * Steelmaking.BLOW_O2_PER_FE;
        ColdCharge.Melt melt = ColdCharge.meltWithCoke(1000, 500, oxygen);
        assertEquals(oxygen, melt.carbonBurnt(), 1e-9);
        assertEquals(4.03, melt.ironMelted(), 0.02);
        assertEquals(0, melt.spareKj(), 1e-9);
        // a hundred ingots take about forty lumps of coke and four minutes
        assertEquals(40.6, 1000 / ColdCharge.ironPerCarbon() / Coking.COKE_CARBON_MOL, 0.2);
        assertEquals(248, 1000 / melt.ironMelted(), 3);
        // the last crumbs: the heat that melts nothing is spare and warms the bath
        ColdCharge.Melt last = ColdCharge.meltWithCoke(1, 500, oxygen);
        assertEquals(1, last.ironMelted(), 1e-9);
        assertTrue(last.spareKj() > 150);
        // no coke, no melting
        assertEquals(0, ColdCharge.meltWithCoke(1000, 0, oxygen).ironMelted(), 1e-9);
    }

    @Test
    void everyPercentOfColdMetalCostsFourteenKelvin() {
        assertEquals(13.9, ColdCharge.chillPerShare(0.01), 0.1);
        assertEquals(0.092, ColdCharge.affordableShare(128), 0.002, "128 K of superheat pays for 9% of cold metal");
        // dissolving: 2% of the bath a second, the heat comes out of the bath
        ColdCharge.Dissolve step = ColdCharge.dissolve(500, 1000, 0);
        assertEquals(20, step.ironMelted(), 1e-9);
        assertEquals(27.3, step.chillK(), 0.2);
        assertEquals(0, ColdCharge.dissolve(0, 1000, 5).ironMelted(), 1e-9);
        assertEquals(5, ColdCharge.dissolve(0, 1000, 5).chillK(), 1e-9);
        // hot metal poured on top dilutes the debt; spare coke heat pays it back
        assertEquals(10, ColdCharge.mixedChill(20, 500, 500, 0), 1e-9);
        assertEquals(0, ColdCharge.reheated(10, 1000, 1000), 1e-9);
        assertEquals(10 - 100 / 46.0, ColdCharge.reheated(10, 1000, 100), 1e-9);
    }

    @Test
    void theFreezingPointRisesAsTheCarbonBurns() {
        assertEquals(1440, ColdCharge.freezingK(Steelmaking.standardPig(100)), 10.0);
        Mixture steel = Steelmaking.pig(100, 0.1, 0, 0, 0);
        assertEquals(1771.5, ColdCharge.freezingK(steel), 0.5);
        assertTrue(ColdCharge.frozen(steel, 1700));
        assertFalse(ColdCharge.frozen(steel, 1800));
        assertFalse(ColdCharge.frozen(Mixture.empty(1550), 300), "an empty vessel is not a frozen heat");
    }

    /** A heat of standard pig with a share of it charged cold at the start; returns the lowest margin over freezing. */
    private static double blowWithCold(double coldShare) {
        Mixture charged = Steelmaking.standardPig(1000 * (1 - coldShare));
        Mixture bath = charged;
        Mixture pig = Steelmaking.standardPig(1000);
        double cold = 1000 * coldShare;
        double chill = 0;
        double margin = Double.POSITIVE_INFINITY;
        for (int second = 0; second < 300 && Steelmaking.phase(bath, Cell.Lining.ACIDIC) != Steelmaking.Phase.END; second++) {
            bath = Steelmaking.blowSecond(bath, Cell.Lining.ACIDIC, Steelmaking.blowOxygen(bath, 1));
            double liquid = Steelmaking.ironMol(bath);
            ColdCharge.Dissolve step = ColdCharge.dissolve(cold, liquid, chill);
            if (step.ironMelted() > 0) {
                Mixture portion = CastIron.portion(pig, step.ironMelted());
                bath = bath.plusAll(portion);
                charged = charged.plusAll(portion);
                cold -= step.ironMelted();
                chill = step.chillK();
            }
            margin = Math.min(margin, Steelmaking.blowTemperature(charged, bath) - chill - ColdCharge.freezingK(bath));
        }
        return margin;
    }

    @Test
    void aStandardHeatCarriesFivePercentColdButNotFifteen() {
        assertTrue(blowWithCold(0) > 100, "no cold metal: " + blowWithCold(0));
        assertTrue(blowWithCold(0.05) > 0, "5% cold pig melts in the blow: " + blowWithCold(0.05));
        assertTrue(blowWithCold(0.15) < 0, "15% chills the heat: " + blowWithCold(0.15));
    }
}
