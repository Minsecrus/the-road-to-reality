package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.Oiling.Make;
import com.trtr.process.Oiling.State;
import org.junit.jupiter.api.Test;

/** 磨损、润滑和凸轮（docs/018 磨损与检修）：有油磨得慢，油干了先费力、发热，再磨穿；凸轮顶几次、多重、赶不赶得上，和吃的功对得上。 */
class WearTest {
    private static final int DAY = (int) (24 * MedicineRules.SECONDS_PER_HOUR);

    /** Days at its own speed until a well-fitted bearing is through; `tended`, it gets oil whenever it begins to want some. */
    private static double lasts(Make make, double hardness, double speed, boolean loaded, State state, boolean tended, int mostDays) {
        Fits.Bearing bearing = new Fits.Bearing(new Fits.Running(Fits.CLEARANCE, 10), 0, hardness, 293);
        for (int second = 0; second < mostDays * DAY; second++) {
            if (tended && state.dryness() > 0) state = state.withOil(Oiling.OIL_MB, state.mineral());
            double drag = Shafting.MACHINE_DRAG * bearing.friction() * state.friction();
            boolean seized = bearing.second(speed, drag, state.rubbed(make, speed, loaded, bearing.kelvin()), 293);
            assertTrue(!seized, "A well-fitted bearing wears, it does not seize");
            state = state.dripped(make, speed, bearing.fit().play() / Fits.WORN_OUT);
            if (bearing.fit().play() >= Fits.WORN_OUT) return (double) second / DAY;
        }
        return mostDays;
    }

    @Test
    void aBearingLivesAsLongAsItIsOiled() {
        State fresh = State.FRESH, dry = fresh.withOil(0, false), oiled = fresh.withOil(Oiling.OIL_MB, true);
        for (Make make : Make.values()) {
            double speed = make == Make.WOOD ? Shafting.MILL : Shafting.LINE;
            assertEquals(1, fresh.friction(), 1e-9, "The drag in Shafting is that of a freshly greased bearing");
            assertTrue(oiled.friction() < 0.6 && dry.friction() > 3, "Oil halves it, dryness trebles it");
            assertEquals(90, lasts(make, 1, speed, true, oiled, true, 90), "In oil a " + make + " bearing is good for months");
            double greased = lasts(make, 1, speed, true, fresh, true, 90), neglected = lasts(make, 1, speed, true, fresh, false, 300), run = lasts(make, 1, speed, true, dry, false, 300);
            assertTrue(greased > 12 && run < neglected && neglected <= greased, make + " in tallow lasts " + greased + " days, forgotten " + neglected + ", dry from the start " + run);
            assertTrue(lasts(make, 1, speed, false, dry, false, 300) >= run, "Idle it lasts no less");
            assertTrue(lasts(make, 1, speed, true, dry.withOff(1), false, 300) < run, "Out of true it goes sooner");
        }
        double wood = lasts(Make.WOOD, 1, Shafting.MILL, true, dry, false, 300), brass = lasts(Make.METAL, 1, Shafting.LINE, true, dry, false, 300);
        assertTrue(wood > 2 && brass < 1 && brass * DAY > 60, "Dry oak at mill speed squeals for days (" + wood + " d), a loaded brass at line speed wipes within the day (" + brass * DAY + " s)");
        assertTrue(lasts(Make.METAL, 4, Shafting.LINE, true, new State(0, false, 0, true), false, 300) > 10 * brass, "A rolling bearing of hard steel outlives it");
        assertTrue(fresh.oilMb() - fresh.dripped(Make.METAL, Shafting.LINE, 0.9).oilMb() > 5 * (fresh.oilMb() - fresh.dripped(Make.METAL, Shafting.LINE, 0).oilMb()), "A slack bearing lets its oil run out");
    }

    /** 一副好好上着油的铜瓦，从新用到穿：振动一路往上爬，离站在旁边听得见的咯噔响还早，纸上已经翻了几番。 */
    @Test
    void theChartClimbsLongBeforeTheKnock() {
        Fits.Bearing bearing = new Fits.Bearing(new Fits.Running(Fits.CLEARANCE, 10), 0, 1, 293);
        State oil = State.FRESH;
        double began = Vibration.of(bearing.fit(), oil, 1, 0, Shafting.LINE).total(), before = began;
        int quadrupled = -1, audible = -1, knocks = -1, through = -1;
        for (int second = 0; second < 90 * DAY && through < 0; second++) {
            if (oil.dryness() > 0) oil = oil.withOil(Oiling.OIL_MB, false);
            bearing.second(Shafting.LINE, Shafting.MACHINE_DRAG, oil.rubbed(Make.METAL, Shafting.LINE, true, bearing.kelvin()), 293);
            Vibration now = Vibration.of(bearing.fit(), oil, 1, 0, Shafting.LINE);
            assertTrue(now.total() >= before - 1e-12, "It never gets better by itself");
            before = now.total();
            if (quadrupled < 0 && before > 4 * began) quadrupled = second;
            if (audible < 0 && now.heard().contains(Vibration.Sound.KNOCK)) audible = second;
            if (knocks < 0 && bearing.fit().play() > Fits.WORN_OUT / 2) knocks = second;
            if (bearing.fit().play() >= Fits.WORN_OUT) through = second;
        }
        assertTrue(0 < quadrupled && quadrupled < audible && audible < knocks && knocks < through, "chart " + quadrupled + ", rod " + audible + ", bare ear " + knocks + ", worn through " + through);
        assertTrue(through - audible > 2 * (through - knocks) && quadrupled < 0.7 * knocks, "The rod gives twice the warning the ear does, the chart more: " + quadrupled + ", " + audible + ", " + knocks + ", " + through);
        // Next door it is heard at half the strength; a few shafts on, not at all.
        Vibration bad = Vibration.of(bearing.fit(), oil, 1, 0, Shafting.LINE), next = Vibration.NONE.hearing(bad, 1);
        assertEquals(bad.total() / 2, next.total(), 1e-9);
        assertTrue(Vibration.NONE.hearing(bad, Vibration.earshot(bad.total())).total() <= Vibration.AUDIBLE);
        assertEquals(Vibration.Sound.WOBBLE, Vibration.of(new Fits.Running(Fits.CLEARANCE, 0), oil.withOff(1), 1, 0, Shafting.LINE).heard().getFirst(), "Out of true it shakes, it does not knock");
        assertEquals(Vibration.Sound.SCREECH, Vibration.of(new Fits.Running(Fits.CLEARANCE, 0), oil.withOil(0, false), 1, 0, Shafting.LINE).heard().getFirst());
    }

    /** 瓦越硬自己越耐磨，轴越吃亏；铜丝电刷几个钟头一副，石墨的用得久得多。 */
    @Test
    void aHardBrassSparesItselfAndEatsTheShaft() {
        double steel = 3, soft = Fits.fromJournal(1, steel), hard = Fits.fromJournal(4, steel);
        assertTrue(soft < 0.3 && hard > 0.5, "Of what is worn off a copper brass's pair " + soft + " is steel, of a hard one's " + hard);
        Fits.Bearing bearing = new Fits.Bearing(new Fits.Running(Fits.CLEARANCE, 0), 0, 1, 293).wearing(soft, 0);
        for (int second = 0; second < 5 * DAY; second++) bearing.second(Shafting.LINE, 1, State.FRESH.rubbed(Make.METAL, Shafting.LINE, true, 320), 293);
        assertEquals(soft * (bearing.fit().gap() - Fits.CLEARANCE), bearing.thinned(), 1e-9, "The gap is what both have lost");
        double copper = 1 / Wear.brush(false) / 3600, carbon = 1 / Wear.brush(true) / 3600;
        assertTrue(copper > 2 && copper < 12 && carbon > 15 * copper, "Gauze brushes last " + copper + " hours, graphite " + carbon);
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

    @Test
    void industrialCeramicsAreHarderThanSteelAndShiftWearToSoftShafts() {
        var alumina = com.trtr.chem.Mixture.of(293, com.trtr.chem.ElectricSubstances.ALUMINA, 4);
        var sic = com.trtr.chem.Mixture.of(293, com.trtr.chem.LateChemSubstances.SILICON_CARBIDE, 4);
        assertTrue(Wear.ceramic(alumina) && Wear.ceramic(sic));
        double hAl = Wear.hardness(alumina), hSic = Wear.hardness(sic);
        assertTrue(hSic > hAl && hAl > 6, "SiC " + hSic + " > Al2O3 " + hAl + " > quenched steel 6");
        double relAl = Wear.pascals(hAl) / Wear.pascals(Wear.COPPER);
        double softShaft = Fits.fromJournal(relAl, 2), hardShaft = Fits.fromJournal(relAl, 8);
        assertTrue(softShaft > hardShaft && softShaft > 0.8, "Ceramic sleeve wears soft shaft (" + softShaft + ") faster than hardened steel (" + hardShaft + ")");
    }
}
