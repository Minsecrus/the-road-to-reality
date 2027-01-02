package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.process.PileTrial.Fan;
import com.trtr.process.PileTrial.Pile;
import com.trtr.process.PileTrial.Plan;
import com.trtr.process.PileTrial.Rod;
import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.BoilerTier;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 反应堆的试算：起堆要多久、停了堆氙怎样起落、冷却没了几时烧坏，一座七米见方的石墨堆推一遍。 */
class PileTrialTest {
    private static final PileRules.Lattice SEVEN = new PileRules.Lattice(280, 0, 63, 252, 1, 0, 0, 0, 7, 7, 7);

    private static Pile cold(double target) {
        Boiler boiler = new Boiler(BoilerTier.STEEL);
        boiler.addWater(4000, true);
        boiler.setSafetyValve(true);
        boiler.recallDraw(900_000, 900_000 / Solutions.VAPORISATION_J_PER_MB); // a turbine takes the steam as it comes
        return new Pile(new PileRules.Core(), SEVEN, Collections.nCopies(6, new Rod(0, 7, 1)), List.of(new Fan(1, 1, boiler, true)), true, true, target, false);
    }

    @Test
    void whatComesIsSeenBeforehand() {
        Pile start = cold(900_000);
        Pile up = PileTrial.after(start, 293, 1800);
        assertTrue(up.core().watts > 500_000 && !up.tripped() && up.core().fuelK < PileRules.TRIP_K, "at power: " + up.core().watts + " W, " + up.core().fuelK + " K");
        assertEquals(0, start.core().watts, "asking does not start it");

        // Left alone it goes on. With the cooling gone a small load only warms it; at three times the power it trips itself,
        // and some minutes later its own decay heat ruins the fuel all the same.
        Plan goes = PileTrial.plan(up, 293, true), mild = PileTrial.plan(up, 293, false);
        assertTrue(goes.trips() < 0 && goes.breaks() < 0 && mild.breaks() < 0 && mild.moments().getLast().fuelK() > up.core().fuelK + 100, "it runs on: " + goes.trips() + " " + goes.why());
        Pile hard = PileTrial.after(new Pile(new PileRules.Core(), SEVEN, start.rods(), Collections.nCopies(4, new Fan(1, 1, null, false)), true, true, 2_700_000, false), 293, 1800);
        Plan lost = PileTrial.plan(hard, 293, false);
        assertTrue(lost.trips() > 20 && lost.trips() < 120 && lost.why().equals("hot") && lost.breaks() > lost.trips() + 60 && lost.moments().getLast().broken() > .3, "no cooling: " + lost.trips() + " " + lost.breaks());

        // Shut down, the xenon first climbs and then dies away.
        Plan off = PileTrial.plan(hard.set(0), 293, true);
        double now = off.at(0).xenon(), most = off.moments().stream().mapToDouble(PileTrial.Moment::xenon).max().orElse(0);
        assertTrue(most > 1.1 * now && off.moments().getLast().xenon() < .2 * now, "xenon " + now + ", at most " + most + ", at last " + off.moments().getLast().xenon());

        // Turbine load loss: blowers keep turning, but steam draw stops, so the boiler stops taking full heat and the core warms up.
        Plan loadLost = PileTrial.planLoadLoss(up, 293);
        double steadyPeak = goes.moments().stream().mapToDouble(PileTrial.Moment::fuelK).max().orElse(0);
        double loadLossPeak = loadLost.moments().stream().mapToDouble(PileTrial.Moment::fuelK).max().orElse(0);
        assertTrue(loadLossPeak > steadyPeak + 40, "Load loss warms the core above steady running: steady " + steadyPeak + " K, load loss " + loadLossPeak + " K");
    }
}
