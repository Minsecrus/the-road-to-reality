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
