package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 机器按转速比推进，零头留到下一秒（docs/018）。 */
class MechanicalPowerTest {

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
