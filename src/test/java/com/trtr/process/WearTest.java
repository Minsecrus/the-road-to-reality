package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.Bearing.Make;
import com.trtr.process.Bearing.Shell;
import com.trtr.process.Bearing.State;
import org.junit.jupiter.api.Test;

/** 磨损、润滑和凸轮（docs/018 磨损与检修）：有油几乎不磨，油干了先费力、发热，再磨穿；凸轮顶几次、多重、赶不赶得上，和吃的功对得上。 */
class WearTest {
    private static final int DAY = (int) (24 * MedicineRules.SECONDS_PER_HOUR);

    /** Days at its own speed until the bearing is through; each dry day it is refilled when `tended`. */
    private static double lasts(Make make, Shell shell, double speed, boolean loaded, State state, boolean tended, int mostDays) {
        for (int second = 0; second < mostDays * DAY; second++) {
            if (tended && state.dryness() > 0) state = new State(state.play(), Bearing.OIL_MB, state.mineral(), state.offMm());
            state = Bearing.second(state, make, shell, speed, loaded, 293);
            if (state.share(make) >= 1) return (double) second / DAY;
        }
        return mostDays;
    }

    @Test
    void aBearingLivesAsLongAsItIsOiled() {
        State fresh = State.FRESH, dry = new State(0, 0, false, 0), oiled = new State(0, Bearing.OIL_MB, true, 0);
        for (Make make : Make.values()) {
            double speed = make == Make.WOOD ? Shafting.MILL : Shafting.LINE;
            assertEquals(1, Bearing.friction(fresh, make, Shell.STOCK), 1e-9, "The drag in Shafting is that of a freshly greased bearing");
            assertTrue(Bearing.friction(oiled, make, Shell.STOCK) < 0.6 && Bearing.friction(dry, make, Shell.STOCK) > 3, "Oil halves it, dryness more than trebles it");
            assertEquals(60, lasts(make, Shell.STOCK, speed, true, fresh, true, 60), "Looked after, a " + make + " bearing is good for months");
            double neglected = lasts(make, Shell.STOCK, speed, true, fresh, false, 200), run = lasts(make, Shell.STOCK, speed, true, dry, false, 200);
            assertTrue(run < neglected && neglected < 60, make + " forgotten lasts " + neglected + " days, dry from the start " + run);
            assertTrue(lasts(make, Shell.STOCK, speed, false, dry, false, 200) >= run, "Idle it lasts no less");
            State crooked = new State(0, 0, false, 1);
            assertTrue(lasts(make, Shell.STOCK, speed, true, crooked, false, 200) < run, "Out of true it goes sooner");
        }
        double wood = lasts(Make.WOOD, Shell.STOCK, Shafting.MILL, true, dry, false, 200), brass = lasts(Make.METAL, Shell.STOCK, Shafting.LINE, true, dry, false, 200);
        assertTrue(wood > 5 && brass < 1 && brass * DAY > 60, "Dry oak at mill speed squeals for weeks (" + wood + " d), a loaded brass at line speed wipes within the day (" + brass * DAY + " s)");
        assertTrue(lasts(Make.METAL, new Shell(5, true), Shafting.LINE, true, dry, false, 200) > 10 * brass, "A rolling bearing of hard steel outlives it");
        State worn = new State(0.9 * Make.METAL.limit, Bearing.OIL_MB, false, 0);
        State next = Bearing.second(worn, Make.METAL, Shell.STOCK, Shafting.LINE, false, 293), sound = Bearing.second(fresh, Make.METAL, Shell.STOCK, Shafting.LINE, false, 293);
        assertTrue(worn.oilMb() - next.oilMb() > 5 * (fresh.oilMb() - sound.oilMb()), "A slack bearing lets its oil run out");
    }

    @Test
    void aCamLiftsWhatItIsPaidFor() {
        double weight = MechanicalPower.TRIP_HAMMER_KG * MechanicalPower.GRAVITY;
        for (Cam cam : new Cam[] {Cam.PLAIN, new Cam(1, 3, 2), new Cam(4, 1, 5), new Cam(3, 2, 0)}) {
            // Ten minutes at mill speed: lifts times weight times height is the work the shaft gave.
            double speed = Shafting.MILL, from = 0, work = 0;
            int lifts = 0;
            for (int second = 0; second < 600; second++, from += speed) {
                lifts += cam.lifts(from, from + speed, Math.PI / 2);
                work += cam.torque(weight, MechanicalPower.GRAVITY).at(speed) * speed;
            }
            assertEquals(300.0 * cam.lobes(), lifts, 1, cam + ": one lift a lobe and turn");
            assertEquals(lifts * weight * cam.drop(speed, MechanicalPower.GRAVITY), work, 0.01 * work, cam + ": paid for lift by lift");
            assertTrue(cam.lands(speed, MechanicalPower.GRAVITY), cam + " lets the hammer down at mill speed");
        }
        assertTrue(!Cam.PLAIN.lands(Shafting.LINE, MechanicalPower.GRAVITY), "At line speed the next lobe catches the hammer in the air");
        // One lobe between two bellows: they take turns. Two lobes: both at once.
        int together = 0, apart = 0;
        Cam single = new Cam(1, 3, 0);
        for (double angle = 0; angle < 100; angle += Math.PI / 2) {
            together += Cam.PLAIN.lifts(angle, angle + Math.PI / 2, 0) * Cam.PLAIN.lifts(angle, angle + Math.PI / 2, Math.PI);
            apart += single.lifts(angle, angle + Math.PI / 2, 0) * single.lifts(angle, angle + Math.PI / 2, Math.PI);
        }
        assertTrue(together > 10 && apart == 0, "Opposite followers: " + together + " strokes together on two lobes, " + apart + " on one");
    }
}
