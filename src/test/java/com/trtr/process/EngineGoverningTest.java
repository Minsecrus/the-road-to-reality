package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.BoilerTier;
import com.trtr.process.SteamRules.Engine;
import org.junit.jupiter.api.Test;

/** 调速器与自动给水（docs/014 蒸汽）的参考值。 */
class EngineGoverningTest {
    @Test
    void onlyTheAtmosphericEngineDoesWithoutAGovernor() {
        assertFalse(EngineGoverning.needsGovernor(Engine.ATMOSPHERIC));
        for (Engine engine : Engine.values()) {
            if (engine != Engine.ATMOSPHERIC) assertTrue(EngineGoverning.needsGovernor(engine), engine.key());
        }
    }

    @Test
    void theHandThrottleAdmitsSteamWhateverTheLoad() {
        assertEquals(1.0, EngineGoverning.steamFraction(false, 1.0, 0.2), 1e-9, "full throttle, light load: full steam");
        assertEquals(0.5, EngineGoverning.steamFraction(false, 0.5, 0.2), 1e-9);
        assertEquals(0.2, EngineGoverning.steamFraction(true, 1.0, 0.2), 1e-9, "the governor admits what the load takes");
        assertEquals(0.5, EngineGoverning.powerFraction(false, 0.5), 1e-9, "a half-open throttle gives half the power");
        assertEquals(1.0, EngineGoverning.powerFraction(true, 0.25), 1e-9, "governed: the hand setting does not matter");
        assertEquals(0.75, EngineGoverning.nextThrottle(1.0), 1e-9);
        assertEquals(1.0, EngineGoverning.nextThrottle(0.25), 1e-9);
    }

    @Test
    void speedFollowsTheBalanceOfThrottleAndLoad() {
        assertEquals(1.0, EngineGoverning.settledSpeed(false, 1.0, 1.0), 1e-9, "full load at full throttle: rated speed");
        assertEquals(1.0, EngineGoverning.settledSpeed(false, 0.5, 0.5), 1e-9, "the throttle set to the load: rated speed");
        assertEquals(2.0, EngineGoverning.settledSpeed(false, 1.0, 0), 1e-9, "no load: twice the speed");
        assertEquals(1.8, EngineGoverning.settledSpeed(false, 1.0, 0.2), 1e-9);
        assertEquals(1.25, EngineGoverning.settledSpeed(false, 1.0, 0.75), 1e-9, "racing starts below three quarters of the throttle");
        assertEquals(0.4, EngineGoverning.settledSpeed(false, 0.25, 0.4), 1e-9, "more load than throttle: it labours");
        assertEquals(1.0, EngineGoverning.settledSpeed(true, 1.0, 1.0), 1e-9);
        assertEquals(1.04, EngineGoverning.settledSpeed(true, 1.0, 0), 1e-9, "4% droop");
        assertEquals(1.032, EngineGoverning.settledSpeed(true, 0.25, 0.2), 1e-9);
    }

    @Test
    void anUngovernedEngineRacesAndTripsAfterAMinute() {
        EngineGoverning.Speed speed = new EngineGoverning.Speed();
        int seconds = 0;
        boolean tripped = false;
        while (!tripped && seconds < 200) {
            tripped = speed.step(false, 1.0, 0.2);
            seconds++;
        }
        assertTrue(tripped && speed.tripped());
        // a few seconds to run up past 125%, then sixty of racing
        assertEquals(65, seconds, 2);
        assertEquals(0, speed.speed(), 1e-9);
        assertFalse(speed.step(false, 1.0, 0.2), "it stays down until reset");
        assertEquals(0, speed.speed(), 1e-9);
        speed.reset();
        speed.step(false, 1.0, 1.0);
        assertTrue(speed.speed() > 0 && !speed.tripped());

        EngineGoverning.Speed governed = new EngineGoverning.Speed();
        for (int second = 0; second < 300; second++) {
            assertFalse(governed.step(true, 1.0, second % 40 < 20 ? 0.1 : 0.9), "a governed engine never trips");
            assertTrue(governed.speed() <= 1.04 + 1e-9);
        }
        assertTrue(governed.speed() >= 1.0, "and holds its speed under a varying load: " + governed.speed());

        EngineGoverning.Speed matched = new EngineGoverning.Speed();
        for (int second = 0; second < 300; second++) assertFalse(matched.step(false, 0.25, 0.2), "throttled down to the load");
        assertEquals(1.2, matched.speed(), 1e-6);
    }

    private static Boiler steaming(double waterMb) {
        Boiler boiler = new Boiler(BoilerTier.COPPER);
        boiler.restore(waterMb, boiler.drumJoules(), 100e6, 0, 0, false, true, true, 0);
        return boiler;
    }

    @Test
    void theFloatStartsThePumpAtHalfAndStopsItAtNineTenths() {
        assertTrue(EngineGoverning.pumping(false, 0.49));
        assertFalse(EngineGoverning.pumping(false, 0.6), "between the marks it stays as it was");
        assertTrue(EngineGoverning.pumping(true, 0.6));
        assertFalse(EngineGoverning.pumping(true, 0.9));

        Boiler boiler = steaming(1000);
        assertEquals(10, EngineGoverning.feedWanted(boiler, true), 1e-9);
        assertEquals(0, EngineGoverning.feedWanted(boiler, false), 1e-9);
        double steam = boiler.steamJoules();
        assertEquals(10, EngineGoverning.feed(boiler, 10, true), 1e-9);
        assertEquals(1010, boiler.waterMb(), 1e-9);
        assertEquals(20_000, steam - boiler.steamJoules(), 1e-6, "2 kJ of steam for every mB lifted");
        assertFalse(boiler.hardWater(), "soft feed into soft water stays soft");
        EngineGoverning.feed(boiler, 10, false);
        assertTrue(boiler.hardWater(), "hard feed makes the lot hard");

        Boiler nearlyFull = steaming(3635);
        assertEquals(5, EngineGoverning.feedWanted(nearlyFull, true), 1e-9, "only just past the stop mark");
        Boiler cold = new Boiler(BoilerTier.COPPER);
        cold.addWater(100, true);
        assertEquals(0, EngineGoverning.feedWanted(cold, true), 1e-9, "no steam, no feed: the first filling is by hand");
    }

    @Test
    void aFedBoilerNeverRunsDry() {
        Boiler boiler = steaming(1900);
        boolean pumping = false;
        double low = Double.POSITIVE_INFINITY;
        for (int second = 0; second < 3600; second++) {
            pumping = EngineGoverning.pumping(pumping, boiler.waterFraction());
            EngineGoverning.feed(boiler, EngineGoverning.feedWanted(boiler, pumping), true);
            boiler.addFuel(1e6);
            assertEquals(SteamRules.Failure.NONE, boiler.step());
            boiler.draw(Engine.ATMOSPHERIC, 1);
            low = Math.min(low, boiler.waterMb());
        }
        // 400 kW of steam boils off 0.8 mB a second: 2880 mB in the hour, more than the 1900 it started with
        assertTrue(low > 1800 && boiler.waterMb() > 1900, "the float held the level: low " + low + ", now " + boiler.waterMb());
    }
}
