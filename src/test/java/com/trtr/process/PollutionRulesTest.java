package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;

import com.trtr.process.PollutionRules.Kind;
import com.trtr.process.PollutionRules.Load;
import com.trtr.process.PollutionRules.Wind;
import org.junit.jupiter.api.Test;

/** 污染与环境的规则（docs/018「污染与环境」、015「环境后果」）。 */
class PollutionRulesTest {
    private static Load acid(double amount) {
        return new Load(amount, 0, 0, 0, 0, 0, 0);
    }

    private static Load water(double amount) {
        return new Load(0, 0, amount, 0, 0, 0, 0);
    }

    @Test
    void emissionsAreSortedIntoTheFourQuantities() {
        assertEquals(Kind.ACID_GAS, PollutionRules.classify("sulfur_dioxide", false, false));
        assertEquals(Kind.ACID_GAS, PollutionRules.classify("hydrochloric_acid", false, false));
        assertEquals(Kind.ACID_GAS, PollutionRules.classify("nitrogen_dioxide", false, false));
        assertEquals(Kind.ACID_GAS, PollutionRules.classify("hydrogen_sulfide", false, false));
        assertEquals(Kind.DUST, PollutionRules.classify("arsenic_trioxide", true, true), "sublimates are fume");
        assertEquals(Kind.DUST, PollutionRules.classify("mercury", false, true), "mercury vapour counts as metal fume");
        assertEquals(Kind.NONE, PollutionRules.classify("carbon_dioxide", false, false));
        assertEquals(Kind.NONE, PollutionRules.classify("nitrogen", false, false));
    }

    @Test
    void everythingDecaysByTheGameDayExceptSolidWaste() {
        Load start = new Load(100, 100, 100, 30, 8, 4, 100);
        Load later = PollutionRules.decay(start, 3);
        assertEquals(25, later.acidGas(), 1e-9, "acid gas halves every day and a half");
        assertEquals(100 * Math.pow(0.5, 0.75), later.dust(), 1e-9, "dust halves every four days");
        assertEquals(50, later.wastewater(), 1e-9, "waste water halves every three days");
        assertEquals(30, later.solidWaste(), 1e-9, "a heap stays until it is carted away");
        assertEquals(8 * Math.pow(0.5, 0.75), later.lead(), 1e-9, "the metals go with the dust");
        assertEquals(100 * Math.pow(0.5, 1.5), later.nutrients(), 1e-9);
        assertEquals(start, PollutionRules.decay(start, 0));
        assertTrue(PollutionRules.decay(start, 30).acidGas() < 1e-3, "a month after the works stop the air is clean");
        assertTrue(PollutionRules.decay(acid(400), 6).clean(), "and the consequences are gone with it");
    }

    @Test
    void windCarriesGasAtMostThreeChunksAndRainWashesItOutSooner() {
        double[] clear = PollutionRules.windShares(false);
        double[] rain = PollutionRules.windShares(true);
        assertEquals(PollutionRules.MAX_DOWNWIND_CHUNKS + 1, clear.length);
        assertEquals(1.0, clear[0] + clear[1] + clear[2] + clear[3], 1e-12, "nothing is lost or made in the wind");
        assertEquals(1.0, rain[0] + rain[1] + rain[2] + rain[3], 1e-12);
        assertTrue(clear[0] > clear[1] && clear[1] > clear[2] && clear[2] > clear[3] && clear[3] > 0);
        assertTrue(rain[0] > clear[0], "rain brings it down near the stack");
        assertEquals(0, rain[3], "and it never reaches the third chunk");
    }

    @Test
    void everyWorldHasOnePrevailingWind() {
        assertEquals(Wind.ofSeed(42), Wind.ofSeed(42));
        EnumSet<Wind> seen = EnumSet.noneOf(Wind.class);
        for (long seed = 0; seed < 200; seed++) {
            Wind wind = Wind.ofSeed(seed);
            assertTrue(wind.dx != 0 || wind.dz != 0);
            seen.add(wind);
        }
        assertEquals(8, seen.size(), "all eight directions occur");
    }

    @Test
    void wasteWaterCountsAcidAlkaliMetalsAndMud() {
        assertEquals(0, PollutionRules.wasteUnits(0, 0, 0), "clean water is not waste");
        assertEquals(2, PollutionRules.wasteUnits(2, 0, 0));
        assertEquals(2, PollutionRules.wasteUnits(-2, 0, 0), "alkali counts as much as acid");
        assertEquals(2 + 5 + 0.3, PollutionRules.wasteUnits(2, 0.5, 3), 1e-12);
        assertEquals(0.1 * 10 * 1 + 0.1 * 13, PollutionRules.tailingsUnits(1, 13), 1e-12, "a tenth of the metal in tailings leaches");
        assertEquals(1.0, PollutionRules.waterShares(false)[0]);
        double[] down = PollutionRules.waterShares(true);
        assertEquals(3, down.length);
        assertEquals(1.0, down[0] + down[1] + down[2], 1e-12);
    }

    @Test
    void wetPyriteDrainsAcidAndSulfideWasteGivesOffGas() {
        assertEquals(PollutionRules.DRAINAGE_PER_BLOCK_DAY * 10, PollutionRules.drainage(10, 1200), 1e-9,
                "ten wet blocks for one game day");
        assertEquals(0, PollutionRules.drainage(0, 1200));
        assertEquals(PollutionRules.SULFIDE_GAS_PER_BLOCK_DAY * 4 / 2, PollutionRules.sulfideGas(4, 600), 1e-9);
    }

    @Test
    void consequencesStartAtTheOnsetAndSaturate() {
        assertEquals(1.0, PollutionRules.cropFactor(acid(PollutionRules.ACID_ONSET), false), "below the onset nothing happens");
        assertEquals(1 - PollutionRules.ACID_CROP_LOSS, PollutionRules.cropFactor(acid(PollutionRules.ACID_FULL), false), 1e-12);
        assertEquals(1 - PollutionRules.ACID_CROP_LOSS, PollutionRules.cropFactor(acid(1e6), false), 1e-12, "and no worse than that");
        double half = (PollutionRules.ACID_ONSET + PollutionRules.ACID_FULL) / 2;
        assertEquals(1 - PollutionRules.ACID_CROP_LOSS / 2, PollutionRules.cropFactor(acid(half), false), 1e-12);
        assertEquals(1 + PollutionRules.RUST_EXTRA / 2, PollutionRules.rustFactor(acid(half)), 1e-12);
        assertEquals(1.0, PollutionRules.rustFactor(Load.CLEAN));
        assertEquals(-PollutionRules.ACID_SOIL_PH_DROP, PollutionRules.soilPhShift(acid(1e6), false), 1e-12);
        assertEquals(0, PollutionRules.foliageStage(acid(PollutionRules.ACID_ONSET)));
        assertEquals(1, PollutionRules.foliageStage(acid(PollutionRules.ACID_ONSET + 1)));
        assertEquals(3, PollutionRules.foliageStage(acid(PollutionRules.ACID_FULL)));
    }

    @Test
    void dirtyWaterHurtsOnlyWhatDrinksIt() {
        Load dirty = water(PollutionRules.WATER_FULL);
        assertEquals(1.0, PollutionRules.cropFactor(dirty, false), "dry-farmed crops do not care");
        assertEquals(1 - PollutionRules.IRRIGATION_CROP_LOSS, PollutionRules.cropFactor(dirty, true), 1e-12);
        assertEquals(-PollutionRules.IRRIGATION_SOIL_PH_DROP, PollutionRules.soilPhShift(dirty, true), 1e-12);
        assertEquals(0, PollutionRules.soilPhShift(dirty, false));
        assertEquals(3.5, PollutionRules.waterPh(dirty), 1e-12);
        assertEquals(7, PollutionRules.waterPh(Load.CLEAN));
        assertEquals(0, PollutionRules.fishFactor(dirty), 1e-12, "the fish are gone");
        assertEquals(1, PollutionRules.fishFactor(Load.CLEAN));
        assertEquals(1, PollutionRules.waterTint(dirty));
        assertEquals(0, PollutionRules.waterTint(Load.CLEAN));
    }

    @Test
    void fertiliserRunOffBloomsGreen() {
        Load bloom = new Load(0, 0, 0, 0, 0, 0, PollutionRules.ALGAE_FULL);
        assertEquals(2, PollutionRules.waterTint(bloom));
        assertEquals(1 - PollutionRules.ALGAE_FISH_LOSS, PollutionRules.fishFactor(bloom), 1e-12);
        assertEquals(1, PollutionRules.fishFactor(new Load(0, 0, 0, 0, 0, 0, PollutionRules.ALGAE_ONSET)));
        assertEquals(7, PollutionRules.waterPh(bloom), "a bloom is not acid");
    }

    @Test
    void limeNeutralisesAndPondsSettle() {
        assertEquals(PollutionRules.POND_RATE, PollutionRules.neutralized(25, 40));
        assertEquals(0.5, PollutionRules.neutralized(0.5, 40), "no more than the lime left");
        assertEquals(0.25, PollutionRules.neutralized(25, 0.25), "no more than the waste there is");
        assertEquals(0, PollutionRules.neutralized(0, 40), "an empty pond does nothing");
        assertEquals(PollutionRules.SETTLING_RATE, PollutionRules.settled(40));
        assertEquals(0.1, PollutionRules.settled(0.1));
        assertArrayEquals(new double[] {10, 0}, PollutionRules.pourIntoPond(25, 10), 1e-12);
        assertArrayEquals(new double[] {25, 15}, PollutionRules.pourIntoPond(25, 40), 1e-12);
        double seconds = PollutionRules.WATER_FULL / PollutionRules.POND_RATE;
        assertTrue(seconds < 120, "one charged pond clears a fully fouled chunk within two minutes");
    }
}
