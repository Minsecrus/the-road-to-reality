package com.trtr.process;

import com.trtr.process.PollutionRules.Load;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 气体、炮烟、污染在分摊和衰减时的总账（docs/018「气体」「污染与环境」、019「通风」）。 */
class PollutionRulesTest {
    private static double sum(double[] shares) {
        double total = 0;
        for (double share : shares) {
            assertTrue(share >= 0);
            total += share;
        }
        return total;
    }

    @Test
    void nothingIsMadeOrLostWhenGasSpreadsOrBurns() {
        for (boolean wet : new boolean[] {false, true}) {
            assertEquals(1, sum(PollutionRules.windShares(wet)), 1e-12, "wind");
            assertEquals(1, sum(PollutionRules.waterShares(wet)), 1e-12, "water");
        }
        int[] room = {9, 4, 12};
        for (boolean heavy : new boolean[] {false, true}) {
            double inRoom = 0;
            for (int layer = 0; layer < room.length; layer++) {
                inRoom += room[layer] * GasRules.roomConcentration(4, room, layer, heavy);
            }
            assertEquals(4, inRoom, 1e-9, heavy ? "heavy gas pools but the total stays" : "light gas");
        }
        for (double share : new double[] {0, 0.3, 0.5}) {
            double[] burnt = MineAir.combustionGases(2, share);
            assertEquals(2, burnt[0] / 2 + burnt[1], 1e-12, "the oxygen is all in the CO and the CO2");
        }
        double[] afterdamp = MineAir.afterdamp(10);
        assertEquals(10, afterdamp[0] + afterdamp[1], 1e-12, "one carbon from each methane");
        assertEquals(0.5 * afterdamp[0] + afterdamp[1] + 10, afterdamp[2], 1e-12, "CO, CO2 and two waters a methane");
    }

    /** 区块隔很久才结算一次：分几次衰减和一次衰减必须一样；固体废物不会自己消失。 */
    @Test
    void decayDoesNotDependOnHowOftenItIsSettled() {
        Load start = new Load(100, 90, 80, 30, 8, 4, 70);
        Load once = PollutionRules.decay(start, 3);
        Load often = start;
        for (int step = 0; step < 12; step++) often = PollutionRules.decay(often, 0.25);
        assertEquals(once.acidGas(), often.acidGas(), 1e-9);
        assertEquals(once.dust(), often.dust(), 1e-9);
        assertEquals(once.wastewater(), often.wastewater(), 1e-9);
        assertEquals(once.lead(), often.lead(), 1e-9);
        assertEquals(once.nutrients(), often.nutrients(), 1e-9);
        assertEquals(30, once.solidWaste(), 1e-9, "a heap stays until it is carted away");
        assertTrue(once.acidGas() < start.acidGas() && PollutionRules.decay(start, 30).acidGas() < 1e-3);
        assertEquals(start, PollutionRules.decay(start, 0));
    }
}
