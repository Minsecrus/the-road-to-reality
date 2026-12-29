package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** docs/018 动力源、负载两张表，docs/013 水力。 */
class MechanicalPowerTest {
    @Test
    void sourceTable() {
        assertEquals(75, MechanicalPower.CRANK_WATTS);
        assertEquals(400, MechanicalPower.WHIM_WATTS);
        assertEquals(400, MechanicalPower.UNDERSHOT_WATTS);
        assertEquals(400, MechanicalPower.OVERSHOT_WATTS_PER_HEAD);
        assertEquals(1200, MechanicalPower.WINDMILL_MAX_WATTS);
    }

    @Test
    void loadTable() {
        assertEquals(150, MechanicalPower.BELLOWS_WATTS);
        assertEquals(300, MechanicalPower.TRIP_HAMMER_WATTS);
        assertEquals(1, MechanicalPower.TRIP_HAMMER_SECONDS);
        assertEquals(2, MechanicalPower.TRIP_HAMMER_FORCE);
        assertEquals(400, MechanicalPower.STAMP_MILL_WATTS);
        assertEquals(4, MechanicalPower.STAMP_MILL_SECONDS);
        assertEquals(300, MechanicalPower.MILLSTONE_WATTS);
        assertEquals(4, MechanicalPower.MILLSTONE_SECONDS);
        assertEquals(300, MechanicalPower.SAW_WATTS);
        assertEquals(6, MechanicalPower.SAW_SECONDS);
        assertEquals(6, MechanicalPower.SAW_PLANKS);
        assertEquals(4, MechanicalPower.HAND_PLANKS);
        assertEquals(100, MechanicalPower.PUMP_MB_PER_SECOND);
        assertEquals(2, MechanicalPower.HOIST_SECONDS);
    }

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
    void windmillSwingsBetweenZeroAndTwelveHundredWatts() {
        assertEquals(1200, MechanicalPower.windmill(127, MechanicalPower.Weather.THUNDER, 1, 1), 1e-9);
        assertEquals(1200, MechanicalPower.windmill(300, MechanicalPower.Weather.THUNDER, 1, 1), 1e-9);
        assertEquals(0, MechanicalPower.windmill(127, MechanicalPower.Weather.THUNDER, 0, 1)); // hemmed in
        assertEquals(240, MechanicalPower.windmill(10, MechanicalPower.Weather.THUNDER, 1, 1), 1e-9); // low ground: a fifth
        // Higher is better; storms beat rain beats fair weather; gusts move it by 40 %.
        double seaLevel = MechanicalPower.windmill(63, MechanicalPower.Weather.CLEAR, 1, 0.5);
        double hilltop = MechanicalPower.windmill(120, MechanicalPower.Weather.CLEAR, 1, 0.5);
        assertEquals(1200 * 0.4 * 0.5 * 0.8, seaLevel, 1e-9);
        assertTrue(hilltop > 2 * seaLevel);
        assertTrue(MechanicalPower.windmill(100, MechanicalPower.Weather.RAIN, 1, 0.5)
                > MechanicalPower.windmill(100, MechanicalPower.Weather.CLEAR, 1, 0.5));
        assertTrue(MechanicalPower.windmill(100, MechanicalPower.Weather.THUNDER, 1, 0.5)
                > MechanicalPower.windmill(100, MechanicalPower.Weather.RAIN, 1, 0.5));
        assertEquals(0.6, MechanicalPower.windmill(100, MechanicalPower.Weather.CLEAR, 1, 0)
                / MechanicalPower.windmill(100, MechanicalPower.Weather.CLEAR, 1, 1), 1e-9);
        assertEquals(0.5, MechanicalPower.windmill(100, MechanicalPower.Weather.CLEAR, 0.5, 1)
                / MechanicalPower.windmill(100, MechanicalPower.Weather.CLEAR, 1, 1), 1e-9);
    }

    @Test
    void pumpTakesTwoHundredWattsPerEightBlocksOfHead() {
        assertEquals(0, MechanicalPower.pump(0));
        assertEquals(200, MechanicalPower.pump(1));
        assertEquals(200, MechanicalPower.pump(8));
        assertEquals(400, MechanicalPower.pump(9));
        assertEquals(800, MechanicalPower.pump(32));
        assertEquals(1600, MechanicalPower.pump(64));
    }

    @Test
    void hoistTakesThreeHundredWattsPerTenBlocks() {
        assertEquals(0, MechanicalPower.hoist(0));
        assertEquals(300, MechanicalPower.hoist(10));
        assertEquals(600, MechanicalPower.hoist(11));
        assertEquals(900, MechanicalPower.hoist(30));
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

    @Test
    void fodderAndCranking() {
        assertEquals(300, MechanicalPower.FODDER_SECONDS_PER_WHEAT);
        assertTrue(MechanicalPower.FODDER_CAPACITY_SECONDS >= 9 * MechanicalPower.FODDER_SECONDS_PER_WHEAT);
        assertTrue(MechanicalPower.CRANK_EXHAUSTION_PER_SECOND > 0);
    }
}
