package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.ClayBody.Clay;
import com.trtr.process.ClayBody.Temper;
import com.trtr.process.ClayBody.Wall;
import org.junit.jupiter.api.Test;

/** 泥料和铸件（docs/012 陶、docs/014 铸铁）：没有样样都好的泥，也没有白来的实心铸件。 */
class ClayAndCastingTest {
    private static ClayBody river(Temper kind, int temper) {
        return new ClayBody(Clay.RIVER, kind, temper, Wall.COILED);
    }

    @Test
    void noClayIsBestForEverything() {
        ClayBody usual = ClayBody.USUAL, rich = river(Temper.SAND, 11), lean = river(Temper.GROG, 43), crumbly = river(Temper.SAND, 67);
        assertEquals(0, usual.cracks(), "three of clay and one of sand, as ever");
        assertEquals(20, usual.heats(20));
        assertEquals(8, usual.casts(8));
        assertEquals(1, usual.seepage(), 1e-9);
        assertTrue(rich.cracks() > 0.3 && rich.seepage() < 0.5 && rich.heats(20) < 15, "rich clay is tight, but it tears as it shrinks and fears the fire");
        assertTrue(lean.cracks() == 0 && lean.heats(20) > 40 && lean.casts(8) > 16 && lean.seepage() > 4, "lean clay stands heat and leaks");
        assertTrue(crumbly.cracks() == 1 && !crumbly.throwable(), "too much grit and it does not hold together");
        ClayBody thrown = rich.withWall(Wall.THROWN);
        assertTrue(thrown.cracks() < rich.cracks() / 2 && thrown.dryingSeconds() < 0.6 * rich.dryingSeconds(), "an even wall shrinks evenly");
        assertTrue(usual.withWall(Wall.THROWN).heats(20) < 20 && !lean.throwable(), "but it is thin for a crucible, and lean clay cannot be thrown");
        assertTrue(new ClayBody(Clay.FIRE, Temper.GROG, 40, Wall.COILED).heats(20) > 50 && Clay.FIRE.hotter > 0, "fireclay and grog outlast them all, for a hotter kiln");
        assertTrue(usual.bursts(1) > 0.5 && usual.bursts(0) == 0 && lean.bursts(0.3) < 0.25, "wet ware bursts");
    }

    @Test
    void greyIronFeedsItselfWhiteIronAndSteelWantRisers() {
        Mixture grey = Steelmaking.pig(100, 3.5, 2.0, 0, 0.1), white = Steelmaking.pig(100, 3.5, 0.5, 0, 0.1),
                steel = com.trtr.chem.IronProperties.withCarbonPercent(Mixture.of(1800, TRTRSubstances.IRON, 100), 0.4);
        assertTrue(Soundness.cavity(grey, 0) < 1 && Soundness.cavity(grey, 1) == 0, "graphite fills most of what the iron shrinks");
        assertTrue(Soundness.cavity(white, 0) > 4 && Soundness.cavity(white, 1) > 1 && Soundness.cavity(white, 3) == 0, "white iron: " + Soundness.cavity(white, 1));
        assertTrue(Soundness.cavity(steel, 2) > 1 && Soundness.cavity(steel, 3) == 0, "steel needs the most of all");
        assertTrue(Soundness.blowholes(CastForm.GRATE, 1) < 0.1 && Soundness.blowholes(CastForm.CYLINDER, 1) >= Soundness.SOUND && Soundness.blowholes(CastForm.CANNON, 1) > 2
                && Soundness.blowholes(CastForm.CANNON, 0) == 0, "thin things may be poured in green sand, a gun may not");
        double hours = 1 / Soundness.cracking(1, 5) / 3600;
        assertTrue(hours > 20 && Soundness.cracking(5, 5) * 3600 > 2 && Soundness.cracking(0.4, 25) == 0, "one per cent lasts " + hours + " h, five not half of one");
        assertTrue(Gunnery.burstChance(2, Gunnery.weakness(grey, 0)) == 0 && Gunnery.burstChance(2, Gunnery.weakness(grey, 3)) > 0.05);
        for (CastForm form : CastForm.values()) assertEquals(form, CastForm.byKey(form.key()));
        assertFalse(CastForm.BELL.open());
    }
}
