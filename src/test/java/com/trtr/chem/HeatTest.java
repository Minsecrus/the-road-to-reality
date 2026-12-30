package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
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
        assertTrue(after(600, FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.FIREWOOD, false)) < 1250, "bare firewood kiln stays below 1250 K");
        assertTrue(after(600, FurnaceParams.potteryKiln(2).targetK(FurnaceFuel.FIREWOOD, false)) < 1250, "two sections are not enough");
        assertTrue(after(90, FurnaceParams.potteryKiln(3).targetK(FurnaceFuel.FIREWOOD, false)) >= 1250, "three sections reach 1250 K in 90 s");
        assertEquals(FurnaceParams.potteryKiln(3).targetK(FurnaceFuel.FIREWOOD, false), FurnaceParams.potteryKiln(9).targetK(FurnaceFuel.FIREWOOD, false), "chimney caps at 3");
    }

    @Test
    void charcoalKilnFiresCruciblesWithoutChimney() {
        assertTrue(after(60, FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.CHARCOAL, false)) >= 1250);
    }

    @Test
    void anyFuelFiresBricks() {
        assertTrue(after(60, FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.FIREWOOD, false)) >= 1050);
    }

    @Test
    void copperMeltsOnlyWithCharcoalAndBlast() {
        assertTrue(after(600, FurnaceParams.crucibleFurnace().targetK(FurnaceFuel.CHARCOAL, false)) < MaterialProperties.COPPER_MELT_K);
        assertTrue(after(600, FurnaceParams.crucibleFurnace().targetK(FurnaceFuel.FIREWOOD, true)) < MaterialProperties.COPPER_MELT_K);
        assertTrue(after(40, FurnaceParams.crucibleFurnace().targetK(FurnaceFuel.CHARCOAL, true)) >= MaterialProperties.COPPER_MELT_K,
                "forty seconds of blast must be enough");
    }

    @Test
    void coolingIsSlowerThanHeating() {
        double hot = 1500;
        assertTrue(hot - Heat.step(hot, Heat.AMBIENT_K) < Heat.step(Heat.AMBIENT_K, hot) - Heat.AMBIENT_K);
        assertEquals(Heat.AMBIENT_K, FurnaceParams.crucibleFurnace().targetK(null, true));
    }
}
