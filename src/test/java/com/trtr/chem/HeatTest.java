package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** docs/012 热模型：哪种燃料、哪种结构够得着哪道门槛。 */
class HeatTest {

    private static double after(int seconds, double target) {
        double temperature = Heat.AMBIENT_K;
        for (int i = 0; i < seconds; i++) {
            temperature = Heat.step(temperature, target);
        }
        return temperature;
    }

    @Test
    void firewoodNeedsThreeChimneySectionsForCrucibles() {
        assertTrue(after(600, Heat.kilnTarget(Heat.Fuel.FIREWOOD, 0)) < 1250, "bare firewood kiln stays below 1250 K");
        assertTrue(after(600, Heat.kilnTarget(Heat.Fuel.FIREWOOD, 2)) < 1250, "two sections are not enough");
        assertTrue(after(90, Heat.kilnTarget(Heat.Fuel.FIREWOOD, 3)) >= 1250, "three sections reach 1250 K in 90 s");
        assertEquals(Heat.kilnTarget(Heat.Fuel.FIREWOOD, 3), Heat.kilnTarget(Heat.Fuel.FIREWOOD, 9), "chimney caps at 3");
    }

    @Test
    void charcoalKilnFiresCruciblesWithoutChimney() {
        assertTrue(after(60, Heat.kilnTarget(Heat.Fuel.CHARCOAL, 0)) >= 1250);
    }

    @Test
    void anyFuelFiresBricks() {
        assertTrue(after(60, Heat.kilnTarget(Heat.Fuel.FIREWOOD, 0)) >= 1050);
    }

    @Test
    void copperMeltsOnlyWithCharcoalAndBlast() {
        assertTrue(after(600, Heat.furnaceTarget(Heat.Fuel.CHARCOAL, false)) < MaterialProperties.COPPER_MELT_K);
        assertTrue(after(600, Heat.furnaceTarget(Heat.Fuel.FIREWOOD, true)) < MaterialProperties.COPPER_MELT_K);
        assertTrue(after(40, Heat.furnaceTarget(Heat.Fuel.CHARCOAL, true)) >= MaterialProperties.COPPER_MELT_K,
                "forty seconds of blast must be enough");
    }

    @Test
    void coolingIsSlowerThanHeating() {
        double hot = 1500;
        assertTrue(hot - Heat.step(hot, Heat.AMBIENT_K) < Heat.step(Heat.AMBIENT_K, hot) - Heat.AMBIENT_K);
        assertEquals(Heat.AMBIENT_K, Heat.furnaceTarget(null, true));
    }

    @Test
    void fireColorFollowsBlackBodyBands() {
        assertEquals(Heat.FireColor.NONE, Heat.FireColor.of(700));
        assertEquals(Heat.FireColor.DARK_RED, Heat.FireColor.of(800));
        assertEquals(Heat.FireColor.CHERRY, Heat.FireColor.of(1100));
        assertEquals(Heat.FireColor.ORANGE_RED, Heat.FireColor.of(1299));
        assertEquals(Heat.FireColor.ORANGE_YELLOW, Heat.FireColor.of(1358));
        assertEquals(Heat.FireColor.YELLOW_WHITE, Heat.FireColor.of(1500));
    }
}
