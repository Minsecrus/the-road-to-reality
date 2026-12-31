package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.Carburising.Profile;
import org.junit.jupiter.api.Test;

/** 渗碳随时间加深，折叠锻焊把碳摊匀而不增减（docs/013）。 */
class CarburisingTest {
    private static final double WROUGHT = 0.05;

    @Test
    void depthGrowsWithTheSquareRootOfTime() {
        assertEquals(1.0, Carburising.depthFraction(1e9), 1e-9);
        assertEquals(2.0, Carburising.depthFraction(400) / Carburising.depthFraction(100), 1e-9, "four times as long, twice as deep");
        double previous = 0;
        for (int seconds = 30; seconds <= 1500; seconds += 30) {
            double surface = Carburising.surfaceCarbon(seconds, WROUGHT);
            assertTrue(surface > previous, "surface carbon rises monotonically");
            previous = surface;
        }
    }

    @Test
    void foldingEvensOutBlisterSteel() {
        Profile blister = Carburising.carburise(WROUGHT, 600, false);
        double mean = blister.mean();
        Profile folded = blister;
        int folds = 0;
        while (!folded.uniform()) {
            folded = folded.folded();
            folds++;
            assertEquals(mean, folded.mean(), 0.011, "folding moves carbon, it does not make any");
        }
        assertTrue(folds < 6);
        assertFalse(folded.blister());
        assertEquals(folded.surface(), folded.core(), 1e-9);
        assertEquals(Profile.uniform(0.8), Profile.uniform(0.8).folded());
    }
}
