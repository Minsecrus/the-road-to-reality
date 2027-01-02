package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Rain into floods, the moon into tides, still water into mud. */
class FloodsTest {
    /** One storm seen from a brook and from a great river: the same water, later and flatter down the river, and the mud before the crest. */
    @Test
    void aBigRiverRisesLaterAndLower() {
        double brook = WaterScale.mbPerSecond(0.3), river = WaterScale.mbPerSecond(8);
        double[] lags = {Floods.lagSeconds(brook), Floods.lagSeconds(river), Floods.lagSeconds(river) * Floods.MUD_LEADS};
        assertTrue(lags[0] > 60 && lags[1] > 5 * lags[0] && lags[1] < 1200, lags[0] + ", " + lags[1]);
        Floods storm = new Floods();
        double[] peak = new double[3], sum = new double[3];
        int[] when = new int[3];
        for (int second = 0; second < 12_000; second++) {
            storm.step(second < 900 ? 1 : Floods.USUAL, 1);
            for (int i = 0; i < 3; i++) {
                double wet = storm.wet(lags[i]);
                sum[i] += wet - Floods.USUAL;
                if (wet > peak[i]) {
                    peak[i] = wet;
                    when[i] = second;
                }
            }
        }
        assertTrue(when[0] >= 900 && when[1] > when[0] + 300 && when[2] < when[1] - 60, "brook " + when[0] + ", river " + when[1] + ", its mud " + when[2]);
        assertTrue(peak[1] < peak[0] - 0.05, peak[0] + ", " + peak[1]);
        assertEquals(sum[0], sum[1], 0.01 * sum[0], "no rain is lost on the way");
        assertEquals(storm.ahead(1, 60).wet(0), after(storm, 1, 60), 1e-9);
    }

    private static double after(Floods storm, double rain, int seconds) {
        Floods copy = new Floods();
        copy.restore(storm.saved());
        copy.step(rain, seconds);
        return copy.wet(0);
    }

    /** Half a day of rain stays in the bed, a whole day brims, a day of thunder puts water on the land. */
    @Test
    void onlyLongRainComesOverTheBanks() {
        double[] stage = new double[3];
        int i = 0;
        for (double[] each : new double[][] {{1, 600}, {1, 1200}, {Floods.THUNDER, 1200}}) {
            Floods storm = new Floods();
            storm.step(each[0], each[1]);
            stage[i++] = Floods.stage(storm.times(0));
        }
        assertEquals(0, Floods.layers(stage[0]), stage[0] + "");
        assertEquals(1, Floods.layers(stage[1]), stage[1] + "");
        assertTrue(Floods.layers(stage[2]) >= 2, stage[2] + "");
        assertEquals(100, Floods.percent(Floods.BANKFULL), 1e-9);
    }

    @Test
    void theMoonMakesTheTide() {
        int highs = 0;
        for (long tick = 1; tick < 8 * 24_000; tick++) if (Tides.rising(tick - 1) && !Tides.rising(tick)) highs++;
        assertTrue(highs == 15 || highs == 16, "two a day, each day a little later: " + highs);
        assertEquals(2, Tides.high(0), 1e-9, "spring tide at the full moon");
        assertEquals(1, Tides.high(2 * 24_000), 1e-9, "neap tide at the half");
        assertEquals(2, Tides.high(4 * 24_000), 1e-9, "spring tide at no moon");
        assertTrue(Tides.high(0) + Tides.surge(1) < Tides.SHORE && Tides.high(0) + Tides.surge(1.75) > Tides.SHORE + 0.8, "only with a storm does it come ashore");
        assertTrue(Tides.salt(2, 2, 0.2, 0.5) > 2 * Tides.salt(2, 2, 0.2, 2) && Tides.salt(0.1, 2, 0.2, 0.5) == 0, "salt goes up the river at high water, further in a drought");
    }

    @Test
    void slackWaterDropsItsMud() {
        double flow = WaterScale.mbPerSecond(5);
        assertTrue(Sediment.trapped(flow, 20_000) > 0.7 && Sediment.trapped(flow, 100) < 0.05, "a lake, not a ditch");
        assertEquals(Sediment.carried(1, flow), Sediment.kept(1, flow, 1e12), 1e-3 * flow / 1000, "a sea keeps it all");
        assertTrue(Sediment.Bed.SAND.scoured(5, 1.7) > Sediment.Bed.CLAY.scoured(5, 1.7) && Sediment.Bed.ROCK.scoured(5, 3) == 0);
    }
}
