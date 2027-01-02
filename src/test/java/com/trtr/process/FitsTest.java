package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.MachineTools.Cause;
import com.trtr.process.MachineTools.Measuring;
import com.trtr.process.MachineTools.Setup;
import com.trtr.process.MachineTools.Tool;
import org.junit.jupiter.api.Test;

/** 尺寸和配合（docs/014 机床）：精度自己长出来，量具省锉工，松紧有后果。 */
class FitsTest {
    private static Setup lathe(double screw) {
        return new Setup(Tool.SCREW_LATHE, screw, 1, Fits.CLEARANCE);
    }

    @Test
    void eachScrewCutsABetterOneUntilTheLatheItselfIsTheLimit() {
        double first = new Setup(Tool.TREADLE_LATHE, Double.NaN, 1, Fits.CLEARANCE).form();
        double screw = first, before;
        int generations = 0;
        do {
            before = screw;
            screw = lathe(screw).form();
            generations++;
        } while (before - screw > 1);
        assertTrue(first > 200 && generations >= 3 && screw < 25, first + " down to " + screw + " in " + generations);
        assertEquals(Cause.FEED, new Setup(Tool.TREADLE_LATHE, Double.NaN, 1, Fits.CLEARANCE).worst(), "a hand-held tool is the first thing to cure");
        assertEquals(Cause.SPINDLE, new Setup(Tool.SCREW_LATHE, screw, 1, 400).worst(), "then a shaking spindle");
        assertEquals(Cause.SPEED, new Setup(Tool.SCREW_LATHE, screw, 3, Fits.CLEARANCE).worst(), "or a shaft that runs too fast for the tool");
        assertTrue(new Setup(Tool.TREADLE_LATHE, first, 1, Fits.CLEARANCE).form() < first / 2, "a slide rest mends even the wooden lathe");
    }

    @Test
    void gaugedPartsGoTogetherAsTheyComeAndOthersAreFiled() {
        Setup good = lathe(25);
        for (double luck = -2; luck <= 2; luck += 0.5) {
            Size gauged = MachineTools.cut(good, Measuring.GAUGE, Double.POSITIVE_INFINITY, 20, luck);
            assertEquals(0, gauged.spare(), "one like another");
            Size byEye = MachineTools.cut(good, Measuring.CALLIPERS, Double.POSITIVE_INFINITY, Double.NaN, luck);
            assertTrue(byEye.spare() >= 0, "metal is left on, never short: " + byEye);
        }
        Size gauged = MachineTools.cut(good, Measuring.GAUGE, Double.POSITIVE_INFINITY, 20, 1);
        assertTrue(pair(gauged, gauged).tight() > Fits.EASY, "any journal goes in any bearing");
        Size byEye = MachineTools.cut(good, Measuring.CALLIPERS, Double.POSITIVE_INFINITY, Double.NaN, 0);
        Fits.Running fit = pair(byEye, byEye);
        assertTrue(fit.tight() < 0, "turned by eye they will not go together");
        int strokes = 0;
        for (Fits.Running next = fit.filed(); !next.equals(fit); next = fit.filed()) {
            fit = next;
            strokes++;
        }
        assertTrue(strokes > 5 && Math.abs(fit.tight() - Fits.EASY) < 1e-9, "filed together in " + strokes + " strokes");
        // A shaft made for one undersized bushing turns in it, and rattles in a true one: only standard work takes standard spares.
        double own = Fits.madeFor(300, 100);
        assertTrue(Fits.running(own, 300, 100).tight() >= Fits.EASY && Fits.running(own, 0, 100).play() > 400, "made for its own bushing and no other");
        assertFalse(MachineTools.passes(new Setup(Tool.TREADLE_LATHE, Double.NaN, 1, Fits.CLEARANCE).form(), 20), "no gauge cures a bad lathe");
        Size finished = MachineTools.cut(new Setup(Tool.GRINDER, 25, 1, Fits.CLEARANCE), Measuring.MICROMETER, 0, Double.NaN, 0);
        assertTrue(finished.form() < 10 && finished.spare() < 0, "ground with nothing left to grind, it comes out small: " + finished);
    }

    private static Fits.Running pair(Size journal, Size seat) {
        return Fits.running(journal.spare(), seat.spare(), journal.form() + seat.form());
    }

    /** 转 seconds 秒，返回抱死没有。 */
    private static boolean run(Fits.Bearing bearing, double speed, boolean oiled, int seconds) {
        Oiling.State film = Oiling.State.FRESH.withOil(Oiling.OIL_MB, oiled);
        for (int i = 0; i < seconds; i++) {
            double drag = Shafting.MACHINE_DRAG * bearing.friction() * film.friction();
            if (bearing.second(speed, drag, film.rubbed(Oiling.Make.METAL, speed, true, bearing.kelvin()), 293)) return true;
        }
        return false;
    }

    @Test
    void tightRunsHotAndSeizesLooseKnocksItselfToPieces() {
        Fits.Running tight = new Fits.Running(15, 5), right = new Fits.Running(75, 10), loose = new Fits.Running(250, 250);
        assertTrue(run(new Fits.Bearing(tight, 0, 1, 293), Shafting.LINE, false, 600), "tight and fast: it seizes");
        Fits.Bearing eased = new Fits.Bearing(tight, 0, 1, 293);
        assertFalse(run(eased, Shafting.MILL, true, 600), "slowly and with oil it beds in");
        assertTrue(eased.fit().gap() > tight.gap(), "and is the easier for it");
        Fits.Bearing good = new Fits.Bearing(right, 0, 1, 293), bad = new Fits.Bearing(loose, 0, 1, 293), oiled = new Fits.Bearing(right, 0, 1, 293);
        int hours = 0;
        while (good.fit().play() < Fits.WORN_OUT && hours < 100) {
            run(good, Shafting.LINE, false, 3600);
            run(bad, Shafting.LINE, false, 3600);
            run(oiled, Shafting.LINE, true, 3600);
            hours++;
            if (hours == 3) assertTrue(bad.fit().play() > 2 * Fits.WORN_OUT / 3 && good.fit().play() < Fits.WORN_OUT / 3, "after three hours " + good.fit() + " " + bad.fit());
        }
        assertTrue(hours >= 5 && hours <= 15 && oiled.fit().play() < 250, hours + " hours in tallow, and in oil only " + oiled.fit());
        Fits.Bearing stuck = new Fits.Bearing(tight, 0, 1, 293);
        run(stuck, Shafting.LINE, false, 600);
        assertTrue(stuck.seized() && stuck.stuck());
        for (int i = 0; i < 10; i++) stuck.file();
        assertFalse(stuck.stuck(), "scraped free");
    }

    @Test
    void theEngineWaitsForTheBoringMill() {
        double cast = 8000, wilkinson = new Setup(Tool.BORING_MILL, Double.NaN, 1, Fits.CLEARANCE).form(),
                screwed = new Setup(Tool.BORING_MILL, 80, 1, Fits.CLEARANCE).form();
        assertTrue(SteamRules.Engine.ATMOSPHERIC.kept(cast) > 0.9, "Newcomen's water seal did not mind a rough cylinder");
        assertTrue(SteamRules.Engine.WATT.kept(cast) < 0.15, "Watt's engine only leaks with one: " + SteamRules.Engine.WATT.kept(cast));
        assertTrue(SteamRules.Engine.WATT.kept(wilkinson) > 0.95, "until Wilkinson bored it");
        double high = SteamRules.Engine.HIGH_PRESSURE.kept(wilkinson);
        assertTrue(high < 0.5 && SteamRules.Engine.HIGH_PRESSURE.kept(screwed) > 0.9, "five atmospheres ask for a screw feed: " + high);
        assertTrue(EngineRules.compression(screwed, 0) > 0.6 && EngineRules.compression(screwed, 0) < EngineRules.Cycle.DIESEL.compression
                && EngineRules.compression(8, 0) > 0.99, "and a diesel for a ground cylinder: " + EngineRules.compression(screwed, 0));
    }
}
