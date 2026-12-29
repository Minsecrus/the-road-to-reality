package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.process.Carburising.Depth;
import com.trtr.process.Carburising.Profile;
import org.junit.jupiter.api.Test;

/** docs/013 渗碳表，以及渗碳 → 淬火 → 回火的整条路线。 */
class CarburisingTest {
    private static final double WROUGHT = 0.05;

    @Test
    void carburisingTable() {
        Profile two = Carburising.carburise(WROUGHT, 120, false);
        assertEquals(0.5, two.surface(), 1e-9);
        assertEquals(Depth.SHALLOW, Carburising.depth(120));
        assertTrue(two.core() < IronProperties.STEEL_CARBON, "the core stays tough");
        assertFalse(two.blister());

        Profile five = Carburising.carburise(WROUGHT, 300, false);
        assertEquals(0.9, five.surface(), 1e-9);
        assertEquals(Depth.MEDIUM, Carburising.depth(300));
        assertFalse(five.blister());

        Profile ten = Carburising.carburise(WROUGHT, 600, false);
        assertEquals(1.2, ten.surface(), 1e-9);
        assertEquals(Depth.THROUGH, Carburising.depth(600));
        assertTrue(ten.blister(), "blister steel");
        assertTrue(ten.core() >= IronProperties.STEEL_CARBON, "high carbon all the way through");
        assertFalse(ten.uniform(), "but uneven: it wants folding");

        assertFalse(Carburising.carburise(WROUGHT, 1200, false).cracked());
        assertTrue(Carburising.carburise(WROUGHT, 1500, false).cracked(), "left too long the skin turns to cast iron");
        assertEquals(Depth.NONE, Carburising.depth(0));
        assertEquals(WROUGHT, Carburising.carburise(WROUGHT, 0, false).surface(), 1e-9);
    }

    @Test
    void depthGrowsWithTheSquareRootOfTime() {
        assertEquals(0.5, Carburising.depthFraction(150), 1e-9);
        assertEquals(1.0, Carburising.depthFraction(600), 1e-9);
        assertEquals(1.0, Carburising.depthFraction(2400), 1e-9);
        assertEquals(2.0, Carburising.depthFraction(400) / Carburising.depthFraction(100), 1e-9, "four times as long, twice as deep");
        double previous = 0;
        for (int seconds = 30; seconds <= 1500; seconds += 30) {
            double surface = Carburising.surfaceCarbon(seconds, WROUGHT);
            assertTrue(surface > previous, "surface carbon rises monotonically");
            previous = surface;
        }
    }

    @Test
    void boneMealCutsTheTimeByThirtyPercent() {
        assertEquals(Carburising.carburise(WROUGHT, 120, false), Carburising.carburise(WROUGHT, 84, true));
        assertEquals(Carburising.carburise(WROUGHT, 600, false), Carburising.carburise(WROUGHT, 420, true));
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
        assertEquals(3, folds);
        assertFalse(folded.blister());
        assertEquals(folded.surface(), folded.core(), 1e-9);
        assertEquals(Profile.uniform(0.8), Profile.uniform(0.8).folded());
    }

    @Test
    void carburisedQuenchedAndTemperedToolSteel() {
        // Five minutes in the box, quenched in water from cherry red, drawn to purple: docs/017 gives 7.1 for 0.8% C.
        Profile steel = Carburising.carburise(WROUGHT, 300, false);
        Treatment purple = new Treatment(Quench.WATER, 0).heatedTo(555);
        assertEquals(7.1, IronProperties.hardness(steel.surface(), purple, 0), 0.05);
        assertEquals(7.1, IronProperties.hardness(0.8, purple, 0), 0.05);
        assertTrue(IronProperties.hardness(steel.surface(), purple, 0) > 7.0, "hard enough to cut granite");
        // A case-hardened axe: hard skin, the toughness of its soft core.
        Profile cased = Carburising.carburise(WROUGHT, 120, false);
        assertEquals(6.0, IronProperties.hardness(cased.surface(), purple, 0), 0.11);
        assertEquals(0.85, IronProperties.toughness(purple, 1, 0, 0, 0, cased.core(), false, false), 0.02);
    }
}
