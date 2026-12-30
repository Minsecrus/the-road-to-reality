package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** docs/018 动力源、负载两张表，docs/013 水力。 */
class MechanicalPowerTest {
    @Test
    void undershotWheelNeedsFlowingUnfrozenWater() {
        assertEquals(400, MechanicalPower.undershot(true, false));
        assertEquals(0, MechanicalPower.undershot(false, false));
        assertEquals(0, MechanicalPower.undershot(true, true));
    }

    @Test
    void overshotWheelGoesWithHeadAndFlow() {
        assertEquals(400, MechanicalPower.overshot(1, 8, false));
        assertEquals(800, MechanicalPower.overshot(2, 8, false));
        assertEquals(1600, MechanicalPower.overshot(4, 8, false));
        assertEquals(1600, MechanicalPower.overshot(7, 8, false)); // at most four blocks of head count
        assertEquals(1600, MechanicalPower.overshot(4, 20, false)); // flow is capped at eight sources
        assertEquals(800, MechanicalPower.overshot(4, 4, false));
        assertEquals(50, MechanicalPower.overshot(1, 1, false));
        assertEquals(0, MechanicalPower.overshot(4, 0, false));
        assertEquals(0, MechanicalPower.overshot(0, 8, false));
        assertEquals(0, MechanicalPower.overshot(4, 8, true)); // frozen in winter
        assertEquals(8, MechanicalPower.FLOW_CAP);
        assertEquals(16, MechanicalPower.FLOW_SEARCH);
    }

    @Test
    void machinesAdvanceInProportionToTheAvailableRatio() {
        // A saw at full speed finishes a log every six seconds.
        double progress = 0;
        int done = 0;
        for (int second = 0; second < 12; second++) {
            double[] step = MechanicalPower.advance(progress, 1.0, MechanicalPower.SAW_SECONDS);
            progress = step[0];
            done += (int) step[1];
        }
        assertEquals(2, done);
        // At half speed it takes twice as long.
        progress = 0;
        done = 0;
        for (int second = 0; second < 12; second++) {
            double[] step = MechanicalPower.advance(progress, 0.5, MechanicalPower.SAW_SECONDS);
            progress = step[0];
            done += (int) step[1];
        }
        assertEquals(1, done);
        // The trip hammer strikes once a second.
        assertArrayEquals(new double[] {0, 1}, MechanicalPower.advance(0, 1.0, MechanicalPower.TRIP_HAMMER_SECONDS), 1e-9);
        assertArrayEquals(new double[] {0.6, 0}, MechanicalPower.advance(0, 0.6, MechanicalPower.TRIP_HAMMER_SECONDS), 1e-9);
        assertArrayEquals(new double[] {0.2, 1}, MechanicalPower.advance(0.6, 0.6, MechanicalPower.TRIP_HAMMER_SECONDS), 1e-9);
    }
}
