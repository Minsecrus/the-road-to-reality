package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Atoms;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chem.WaterChemistry;
import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.BoilerTier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What natural water carries, and what each way of treating it takes out: nothing vanishes, it lies in the device. */
class WaterTreatmentTest {
    @BeforeAll
    static void chemistry() {
        WaterChemistry.init();
        OrganicSubstances.bootstrap();
    }

    private static Mixture all(Solution water) {
        return water.solutes().plusAll(water.suspended()).plus(TRTRSubstances.WATER, water.waterMb() / Solution.WATER_MOLAR_MASS);
    }

    @Test
    void natureSeasonsWaterAndTreatmentTakesItOut() {
        Solution low = WaterQuality.season(Solution.water(1000), WaterQuality.river(0.16, 0.16, 0));
        Solution flood = WaterQuality.season(Solution.water(1000), WaterQuality.river(1, 1, 0));
        Solution well = WaterQuality.season(Solution.water(1000), WaterQuality.ground(1));
        assertTrue(low.suspended().isEmpty() && WaterQuality.turbidity(flood) > 0.5, "clear at low water, brown in flood");
        assertTrue(WaterQuality.hardness(flood) < WaterQuality.hardness(low) && WaterQuality.hardness(well) > 5 * WaterQuality.hardness(low), "a flood is softer, a limestone well far harder");
        assertTrue(WaterQuality.fresh(low) && WaterQuality.fresh(well) && WaterQuality.fresh(flood) && !WaterQuality.fresh(Solution.of(1000, FluidSubstances.SULFURIC_ACID, 0.01)));
        assertEquals(Solution.water(1000), WaterQuality.plain(flood), "in a pail it is just water");

        // Settled, strained, limed, softened: the mud, the chalk and the calcium are all still somewhere.
        WaterTreatment.Parted settled = WaterTreatment.settle(flood), strained = WaterTreatment.strain(settled.water());
        Atoms.assertConserved(Atoms.of(all(flood)), Atoms.of(all(strained.water()), settled.caught(), strained.caught()), "settled and strained");
        assertTrue(WaterQuality.turbidity(strained.water()) < 0.02);
        WaterTreatment.Limed limed = WaterTreatment.lime(well, 1);
        Atoms.assertConserved(Atoms.of(all(well), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, limed.lime())), Atoms.of(all(limed.water()), limed.caught()), "lime softening");
        assertEquals(WaterQuality.ground(1).sulfate(), WaterQuality.hardness(limed.water()), 1e-4, "lime leaves the hardness that boiling leaves");
        WaterTreatment.Softened softened = WaterTreatment.soften(limed.water(), WaterTreatment.EXCHANGE_MOL);
        assertEquals(0, WaterQuality.hardness(softened.water()), 1e-9, "zeolite takes that too");
        assertEquals(0, WaterTreatment.soften(well, 0).exchanged(), 1e-12, "until it is spent");
        assertEquals(limed.water().solutes().amountOf(FluidSubstances.ANHYDRITE), softened.exchanged(), 1e-9);

        // The same water in a boiler at full fire: usual river water costs two percent an hour, the well five times that, softened nothing.
        assertEquals(0.02, scaleAfterAnHour(WaterQuality.usualHardness()), 0.002);
        assertEquals(0.02 * WaterQuality.hardness(well) / WaterQuality.usualHardness(), scaleAfterAnHour(WaterQuality.hardness(well)), 0.02);
        assertEquals(0, scaleAfterAnHour(WaterQuality.hardness(softened.water())), 1e-12);
    }

    private static double scaleAfterAnHour(double hardness) {
        Boiler boiler = new Boiler(BoilerTier.WROUGHT_IRON);
        boiler.addWater(SteamRules.WATER_CAPACITY_MB, hardness, 373);
        for (int second = 0; second < 3600; second++) {
            boiler.addWater(SteamRules.WATER_CAPACITY_MB - boiler.waterMb(), hardness, 373);
            boiler.addFuel(Math.max(0, 2 * BoilerTier.WROUGHT_IRON.maxFireWatts() - boiler.fuelJoules()));
            boiler.ignite();
            assertEquals(SteamRules.Failure.NONE, boiler.step());
            boiler.bleed(boiler.steamJoules());
        }
        return boiler.scale();
    }

    @Test
    void acidMineWaterTurnsToGypsumAndMetalSludge() {
        Solution sour = WaterQuality.season(Solution.of(10_000, Mixture.empty(Heat.AMBIENT_K).plus(FluidSubstances.SULFURIC_ACID, 0.5).plus(FluidSubstances.COPPER_SULFATE, 0.2)
                .plus(ElectricSubstances.ZINC_SULFATE, 0.1).plus(FluidSubstances.FERROUS_SULFATE, 0.3), Heat.AMBIENT_K), WaterQuality.river(0.16, 0.16, 0));
        WaterTreatment.Limed limed = WaterTreatment.lime(sour, 10);
        assertEquals(1.1, limed.lime(), 0.02, "as much lime as there is acid and metal, and no more");
        Atoms.assertConserved(Atoms.of(all(sour), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, limed.lime())), Atoms.of(all(limed.water()), limed.caught()), "liming", com.trtr.chem.Element.C, com.trtr.chem.Element.O);
        assertEquals(7, limed.water().pH(), 0.01);
        assertEquals(0, limed.water().solutes().amountOf(FluidSubstances.COPPER_SULFATE) + limed.water().solutes().amountOf(ElectricSubstances.ZINC_SULFATE), 1e-9);
        assertTrue(limed.caught().amountOf(FluidSubstances.GYPSUM) > 0.5 && limed.caught().amountOf(TRTRSubstances.COPPER_OXIDE) > 0.17, "gypsum and copper lie in the basin: " + limed.caught());
        assertEquals(0.2, WaterTreatment.lime(sour, 0.2).lime(), 1e-9, "short of lime it does what it can");
        assertTrue(WaterTreatment.lime(sour, 0.2).water().pH() < 3);
    }

    @Test
    void slimeEatsPhenolButNotTarAndNotInTheCold() {
        assertTrue(WaterTreatment.digestible(OrganicSubstances.PHENOL) && !WaterTreatment.digestible(FluidSubstances.SODIUM_BICARBONATE)
                && !WaterTreatment.digestible(OrganicSubstances.NAPHTHALENE) && !WaterTreatment.digestible(TRTRSubstances.CARBON_DIOXIDE));
        Solution liquor = Solution.of(200, Mixture.empty(Heat.AMBIENT_K).plus(OrganicSubstances.PHENOL, 0.002), Heat.AMBIENT_K);
        WaterTreatment.Digested grown = WaterTreatment.digest(liquor, 1);
        assertEquals(WaterTreatment.DIGESTED_SHARE, 1 - grown.water().solutes().amountOf(OrganicSubstances.PHENOL) / 0.002, 1e-9);
        assertEquals(0.002 * 7 * 32 * WaterTreatment.DIGESTED_SHARE, grown.eaten(), 1e-9, "seven oxygens to a phenol");
        assertTrue(WaterTreatment.digest(liquor.scaled(100), 1).eaten() < 2, "it can only eat so fast");
        assertEquals(0, WaterTreatment.digest(liquor.atTemperature(275), 1).eaten(), 1e-12);
        assertFalse(WaterTreatment.poisonous(liquor));
        assertTrue(WaterTreatment.poisonous(Solution.of(1000, FluidSubstances.COPPER_SULFATE, 0.01)) && WaterTreatment.poisonous(Solution.of(1000, FluidSubstances.SULFURIC_ACID, 0.01)));
    }
}
