package com.trtr.process;

import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 溶液的单元操作（docs/018「溶液」）与 016 的水溶液反应、危险物。 */
class SolutionsTest {
    private static final Mixture NONE = Mixture.empty(293);

    @Test
    void leachingWoodAshTakesThePotashAndLeavesTheRest() {
        Solutions.Separation leached = Solutions.dissolve(Solution.water(500), Brines.woodAsh().scaled(4));
        assertEquals(1.2, leached.solution().solutes().amountOf(POTASSIUM_CARBONATE), 1e-9);
        assertEquals(0, leached.solids().amountOf(POTASSIUM_CARBONATE), 1e-9);
        assertEquals(4.8, leached.solids().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9);
        assertEquals(2.0, leached.solids().amountOf(TRTRSubstances.SILICA), 1e-9);
        Solutions.Evaporation dried = Solutions.evaporate(leached.solution().atTemperature(373), 1e9, true);
        assertEquals(1.2, dried.crystals().amountOf(POTASSIUM_CARBONATE), 1e-9, "boiled dry: all the potash");
        assertEquals(1.0, dried.crystals().purityOf(POTASSIUM_CARBONATE), 1e-9);
        assertEquals(500, dried.evaporatedMb(), 1e-6);
    }

    @Test
    void dissolvingStopsAtSaturation() {
        double limit = Solubility.maxMoles(SODIUM_CHLORIDE, 100, 293);
        Solutions.Separation result = Solutions.dissolve(Solution.water(100), Mixture.of(293, SODIUM_CHLORIDE, 2));
        assertEquals(limit, result.solution().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        assertEquals(2 - limit, result.solids().amountOf(SODIUM_CHLORIDE), 1e-9);
        Solutions.Separation again = Solutions.dissolve(result.solution(), result.solids());
        assertEquals(2 - limit, again.solids().amountOf(SODIUM_CHLORIDE), 1e-9, "a saturated liquor takes no more");
    }

    @Test
    void seaWaterGivesGypsumFirstThenSaltAndLeavesBittern() {
        Solution sea = Brines.seaWater(1000);
        assertEquals(0.6, sea.solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        Solutions.Evaporation first = Solutions.evaporate(sea, 400, false);
        assertTrue(first.crystals().amountOf(GYPSUM) > 0.001, "gypsum comes out first");
        assertEquals(0, first.crystals().amountOf(SODIUM_CHLORIDE), 1e-9, "no salt yet");
        Solutions.Evaporation second = Solutions.evaporate(first.solution(), 1e9, false);
        double salt = second.crystals().amountOf(SODIUM_CHLORIDE);
        assertEquals(0.546, salt, 0.005, "about nine tenths of the salt");
        assertEquals(0, second.crystals().amountOf(MAGNESIUM_CHLORIDE), 1e-9, "magnesium stays in the bittern");
        assertEquals(0.05, second.solution().solutes().amountOf(MAGNESIUM_CHLORIDE), 1e-9);
        assertEquals(Solutions.bitternFloorMb(second.solution()), second.solution().waterMb(), 0.5);
        assertTrue(second.solution().waterMb() > 5 && second.solution().waterMb() < 12, "a few mB of bittern");
        // matter is conserved
        assertEquals(0.01, first.crystals().amountOf(GYPSUM) + second.crystals().amountOf(GYPSUM)
                + second.solution().solutes().amountOf(ANHYDRITE), 1e-9);
        assertEquals(0.6, salt + second.solution().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        // boiling goes all the way and brings the magnesium down with the rest
        Solutions.Evaporation boiled = Solutions.evaporate(sea, 1e9, true);
        assertEquals(0.05, boiled.crystals().amountOf(MAGNESIUM_CHLORIDE), 1e-9);
        assertTrue(boiled.solution().isEmpty());
    }

    @Test
    void recrystallisationRemovesEightyPercentOfImpurityAndLosesFifteenOfProduct() {
        Mixture crude = Mixture.of(293, POTASSIUM_NITRATE, 10).plus(SODIUM_CHLORIDE, 1)
                .plus(TRTRSubstances.SILICA, 0.5);
        Solutions.Recrystallisation once = Solutions.recrystallise(crude, POTASSIUM_NITRATE);
        assertEquals(8.5, once.crystals().amountOf(POTASSIUM_NITRATE), 1e-6);
        assertEquals(0.2, once.crystals().amountOf(SODIUM_CHLORIDE), 1e-6);
        assertEquals(0, once.crystals().amountOf(TRTRSubstances.SILICA), 1e-9);
        assertEquals(0.5, once.residue().amountOf(TRTRSubstances.SILICA), 1e-9, "grit stays on the filter");
        assertEquals(1.5, once.motherLiquor().solutes().amountOf(POTASSIUM_NITRATE), 1e-6);
        assertEquals(0.8, once.motherLiquor().solutes().amountOf(SODIUM_CHLORIDE), 1e-6);
        assertEquals(10.0 / 11.5, crude.purityOf(POTASSIUM_NITRATE), 1e-9);
        assertEquals(8.5 / 8.7, once.crystals().purityOf(POTASSIUM_NITRATE), 1e-6);
        Solutions.Recrystallisation twice = Solutions.recrystallise(once.crystals(), POTASSIUM_NITRATE);
        assertEquals(8.5 * 0.85, twice.crystals().amountOf(POTASSIUM_NITRATE), 1e-6);
        assertEquals(0.04, twice.crystals().amountOf(SODIUM_CHLORIDE), 1e-6);
        assertTrue(twice.crystals().purityOf(POTASSIUM_NITRATE) > 0.994);
    }

    @Test
    void anOrdinaryVesselCoolsOutDirtyCrystals() {
        Solution hot = Solutions.dissolve(Solution.water(411).atTemperature(373),
                Mixture.of(293, POTASSIUM_NITRATE, 10).plus(SODIUM_CHLORIDE, 1)).solution();
        Solutions.Separation chilled = Solutions.chill(hot, 293);
        double nitre = chilled.solids().amountOf(POTASSIUM_NITRATE);
        assertEquals(10 - Solubility.maxMoles(POTASSIUM_NITRATE, 411, 293), nitre, 1e-6, "everything above saturation");
        assertEquals(nitre / 10, chilled.solids().amountOf(SODIUM_CHLORIDE), 1e-6, "impurity comes down in proportion");
        assertEquals(10.0 / 11, chilled.solids().purityOf(POTASSIUM_NITRATE), 1e-6, "no purer than before");
        Solutions.Separation pond = Solutions.crystallise(hot, 293);
        assertTrue(pond.solids().purityOf(POTASSIUM_NITRATE) > chilled.solids().purityOf(POTASSIUM_NITRATE));
        assertTrue(Solutions.crystallise(Solution.of(1000, SODIUM_CHLORIDE, 1).atTemperature(373), 293).solids().isEmpty(),
                "nothing crystallises from an unsaturated liquor");
    }

    @Test
    void alumAndBlueVitriolAlsoCropOnCooling() {
        Solutions.Recrystallisation alum = Solutions.recrystallise(Mixture.of(293, ALUM, 2), ALUM);
        assertEquals(1.7, alum.crystals().amountOf(ALUM), 1e-6);
        // copper sulfate: 21 of 75 stays dissolved, so less than the 85% cap comes out
        Solutions.Recrystallisation vitriol = Solutions.recrystallise(Mixture.of(293, COPPER_SULFATE, 1), COPPER_SULFATE);
        assertEquals(1 - 21.0 / 75, vitriol.crystals().amountOf(COPPER_SULFATE), 1e-6);
    }

    @Test
    void acidAndAlkaliNeutraliseAndWarmUp() {
        Solutions.Mixed mixed = Solutions.mix(Solution.of(500, SODIUM_HYDROXIDE, 1), Solution.of(500, HYDROCHLORIC_ACID, 1),
                FluidReactions.AQUEOUS);
        Solution salt = mixed.solution();
        assertEquals(1, salt.solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        assertEquals(0, salt.solutes().amountOf(SODIUM_HYDROXIDE), 1e-9);
        assertEquals(1000 + Solution.WATER_MOLAR_MASS, salt.waterMb(), 1e-6, "one mole of water formed");
        assertEquals(7, salt.pH(), 1e-9);
        assertEquals(57_000, mixed.heatJ(), 1e-6);
        assertEquals(293 + 57_000 / (salt.massG() * 4.18), salt.temperatureK(), 1e-6);
        assertFalse(mixed.spatter());
        Solutions.Mixed excess = Solutions.mix(Solution.of(500, SODIUM_HYDROXIDE, 1), Solution.of(500, SULFURIC_ACID, 1),
                FluidReactions.AQUEOUS);
        assertEquals(0.5, excess.solution().solutes().amountOf(SODIUM_SULFATE), 1e-9);
        assertEquals(0.5, excess.solution().solutes().amountOf(SULFURIC_ACID), 1e-9, "limiting reagent");
        assertTrue(excess.solution().pH() < 1);
    }

    @Test
    void pourAcidIntoWaterNeverWaterIntoAcid() {
        Solution oilOfVitriol = Solution.of(0, SULFURIC_ACID, 1);
        Solution water = Solution.water(1000);
        Solutions.Mixed right = Solutions.mix(water, oilOfVitriol, FluidReactions.AQUEOUS);
        assertFalse(right.spatter(), "acid into water only warms");
        double fraction = right.solution().massFraction(SULFURIC_ACID);
        assertEquals(74_000 * (1 - fraction), right.heatJ(), 1e-6);
        assertEquals(293 + 14.7, right.solution().temperatureK(), 0.2);
        Solutions.Mixed wrong = Solutions.mix(oilOfVitriol, water, FluidReactions.AQUEOUS);
        assertTrue(wrong.spatter(), "water into concentrated acid spatters");
        assertEquals(right.heatJ(), wrong.heatJ(), 1e-6, "the heat is the same either way");
        Solutions.Mixed small = Solutions.mix(Solution.of(0, SULFURIC_ACID, 10), Solution.water(100), FluidReactions.AQUEOUS);
        assertTrue(small.spatter() && small.solution().temperatureK() > 303, "a little water in a lot of acid");
        assertEquals(373, Solutions.heated(Solution.water(100), 1e9).temperatureK(), 1e-9, "heating stops at the boil");
        assertFalse(Solutions.mix(Solution.of(900, SULFURIC_ACID, 1), water, FluidReactions.AQUEOUS).spatter(),
                "dilute acid takes water quietly");
    }

    @Test
    void ironScrapCementsCopperOutOfVitriolWater() {
        Solution vitriol = Solution.of(1000, COPPER_SULFATE, 1);
        Solutions.Reacted reacted = Solutions.react(vitriol, Mixture.of(293, TRTRSubstances.IRON, 3), FluidReactions.AQUEOUS);
        assertTrue(reacted.occurred());
        assertEquals(1, reacted.solution().suspended().amountOf(TRTRSubstances.COPPER), 1e-9, "copper mud");
        assertEquals(1, reacted.solution().solutes().amountOf(FERROUS_SULFATE), 1e-9);
        assertEquals(0, reacted.solution().solutes().amountOf(COPPER_SULFATE), 1e-9);
        assertEquals(2, reacted.sediment().amountOf(TRTRSubstances.IRON), 1e-9, "unused scrap stays on the bottom");
        assertFalse(Solutions.react(reacted.solution(), reacted.sediment(), FluidReactions.AQUEOUS).occurred(), "steady state");
    }

    @Test
    void ironDissolvesInDiluteAcidGivingHydrogen() {
        Solutions.Reacted reacted = Solutions.react(Solution.of(1000, SULFURIC_ACID, 1),
                Mixture.of(293, TRTRSubstances.IRON, 0.4), FluidReactions.AQUEOUS);
        assertEquals(0.4, reacted.gas().amountOf(TRTRSubstances.HYDROGEN), 1e-9);
        assertEquals(0.4, reacted.solution().solutes().amountOf(FERROUS_SULFATE), 1e-9);
        assertEquals(0.6, reacted.solution().solutes().amountOf(SULFURIC_ACID), 1e-9);
    }

    @Test
    void milkOfLimeCausticisesPotashAndSoda() {
        Solution potash = Solution.of(1000, POTASSIUM_CARBONATE, 1)
                .withSuspended(Mixture.of(293, TRTRSubstances.CALCIUM_HYDROXIDE, 1.5));
        Solutions.Reacted lye = Solutions.react(potash, NONE, FluidReactions.AQUEOUS);
        assertEquals(2, lye.solution().solutes().amountOf(POTASSIUM_HYDROXIDE), 1e-9);
        assertEquals(1, lye.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9, "chalk mud to filter off");
        assertTrue(lye.solution().pH() > 13.9);
        Solutions.Reacted soda = Solutions.react(Solution.of(1000, SODIUM_CARBONATE, 1)
                .withSuspended(Mixture.of(293, TRTRSubstances.CALCIUM_HYDROXIDE, 1)), NONE, FluidReactions.AQUEOUS);
        assertEquals(2, soda.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-9);
    }

    @Test
    void nitreBedLiquorAndPotashGiveSaltpetre() {
        Solutions.Mixed mixed = Solutions.mix(Solution.of(500, CALCIUM_NITRATE, 0.5), Solution.of(500, POTASSIUM_CARBONATE, 0.6),
                FluidReactions.AQUEOUS);
        assertEquals(1.0, mixed.solution().solutes().amountOf(POTASSIUM_NITRATE), 1e-9);
        assertEquals(0.5, mixed.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9);
        assertEquals(0.1, mixed.solution().solutes().amountOf(POTASSIUM_CARBONATE), 1e-9);
        assertEquals(0, mixed.solution().solutes().amountOf(CALCIUM_NITRATE), 1e-9);
    }

    @Test
    void limeAndSulfuricAcidThrowDownGypsum() {
        Solutions.Reacted reacted = Solutions.react(Solution.of(1000, SULFURIC_ACID, 1)
                .withSuspended(Mixture.of(293, TRTRSubstances.CALCIUM_HYDROXIDE, 1)), NONE, FluidReactions.AQUEOUS);
        double dissolved = reacted.solution().solutes().amountOf(ANHYDRITE);
        assertTrue(dissolved < 0.02, "calcium sulfate is barely soluble");
        assertEquals(1 - dissolved, reacted.solution().suspended().amountOf(GYPSUM), 1e-6);
        assertEquals(7, reacted.solution().pH(), 1e-6);
        // limestone fizzes
        Solutions.Reacted fizz = Solutions.react(Solution.of(1000, HYDROCHLORIC_ACID, 2),
                Mixture.of(293, TRTRSubstances.CALCIUM_CARBONATE, 1), FluidReactions.AQUEOUS);
        assertEquals(1, fizz.gas().amountOf(TRTRSubstances.CARBON_DIOXIDE), 1e-9);
        assertEquals(1, fizz.solution().solutes().amountOf(CALCIUM_CHLORIDE), 1e-9);
    }

    @Test
    void theStillSeparatesByBoilingPoint() {
        Solution pot = Solution.of(180, NITRIC_ACID, 1).plusSolute(SULFURIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 0.2);
        Mixture distillate = Mixture.empty(293);
        java.util.List<String> order = new java.util.ArrayList<>();
        for (int i = 0; i < 400 && order.size() < 3; i++) {
            Distillation.Step step = Distillation.step(pot, 900, 0.5);
            pot = step.pot();
            for (var substance : step.vapour().components()) {
                if (!order.contains(substance.id())) order.add(substance.id());
            }
            distillate = distillate.plusAll(step.vapour());
        }
        assertEquals(java.util.List.of("nitric_acid", "water", "sulfuric_acid"), order, "lowest boiling point first");
        // a cooler fire takes the nitric acid and the water and leaves the oil of vitriol
        Solution second = Solution.of(180, NITRIC_ACID, 1).plusSolute(SULFURIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 0.2);
        Mixture over = Mixture.empty(293);
        for (int i = 0; i < 400; i++) {
            Distillation.Step step = Distillation.step(second, 500, 0.5);
            second = step.pot();
            over = over.plusAll(step.vapour());
        }
        assertEquals(1, over.amountOf(NITRIC_ACID), 1e-9);
        assertEquals(180 / Solution.WATER_MOLAR_MASS, over.amountOf(TRTRSubstances.WATER), 1e-6);
        assertEquals(0, over.amountOf(SULFURIC_ACID), 1e-9);
        assertEquals(1, second.solutes().amountOf(SULFURIC_ACID), 1e-9);
        assertEquals(0.2, second.solutes().amountOf(SODIUM_CHLORIDE), 1e-9, "salt never distils");
        assertTrue(second.isConcentratedSulfuric());
        Solution condensed = Distillation.condense(over, 300);
        assertEquals(180, condensed.waterMb(), 1e-6);
        assertEquals(1, condensed.solutes().amountOf(NITRIC_ACID), 1e-9);
        // a fire below the boiling point only warms the pot
        Distillation.Step warm = Distillation.step(Solution.water(100), 350, 1);
        assertTrue(warm.vapour().isEmpty());
        assertTrue(warm.pot().temperatureK() > 293);
        // dissolved gas is driven off first
        Distillation.Step degas = Distillation.step(Solution.of(1000, AMMONIA, 1).atTemperature(329), 900, 5);
        assertEquals(1, degas.vapour().amountOf(AMMONIA), 1e-9);
    }

    @Test
    void eachTowerSegmentAbsorbsFortyPercentOfWhatIsLeft() {
        assertEquals(0.4, Absorption.fraction(1), 1e-9);
        assertEquals(0.64, Absorption.fraction(2), 1e-9);
        assertEquals(1 - Math.pow(0.6, 5), Absorption.fraction(5), 1e-9);
        Mixture gas = Mixture.of(293, HYDROCHLORIC_ACID, 1).plus(NITROGEN, 4);
        Absorption.Pass pass = Absorption.pass(gas, Solution.water(1000), 3, FluidReactions.AQUEOUS);
        assertEquals(0.784, pass.liquid().solutes().amountOf(HYDROCHLORIC_ACID), 1e-9);
        assertEquals(0.216, pass.exhaust().amountOf(HYDROCHLORIC_ACID), 1e-9);
        assertEquals(4, pass.exhaust().amountOf(NITROGEN), 1e-9, "nitrogen passes through");
        assertTrue(pass.liquid().pH() < 1);
        Absorption.Pass dry = Absorption.pass(gas, Solution.EMPTY, 3, FluidReactions.AQUEOUS);
        assertEquals(1, dry.exhaust().amountOf(HYDROCHLORIC_ACID), 1e-9, "no spray, no absorption");
        // SO3 becomes sulfuric acid in the spray
        Absorption.Pass acid = Absorption.pass(Mixture.of(293, SULFUR_TRIOXIDE, 1), Solution.water(1000), 1, FluidReactions.AQUEOUS);
        // ... but in plain water half of what the segment should take goes through as acid mist (LateHazards.mistFraction)
        assertEquals(0.2, acid.liquid().solutes().amountOf(SULFURIC_ACID), 1e-9);
        assertEquals(0.8, acid.exhaust().amountOf(SULFUR_TRIOXIDE), 1e-9);
        assertEquals(1000 - 0.2 * Solution.WATER_MOLAR_MASS, acid.liquid().waterMb(), 1e-6);
        // a saturated spray takes no more
        double limit = Solubility.maxMoles(CHLORINE, 100, 293);
        Absorption.Pass chlorine = Absorption.pass(Mixture.of(293, CHLORINE, 5), Solution.water(100), 5, FluidReactions.AQUEOUS);
        assertEquals(limit, chlorine.liquid().solutes().amountOf(CHLORINE), 1e-9);
        // an alkaline spray keeps taking acid gas
        Absorption.Pass scrub = Absorption.pass(Mixture.of(293, HYDROCHLORIC_ACID, 1), Solution.of(1000, SODIUM_HYDROXIDE, 1), 2,
                FluidReactions.AQUEOUS);
        assertEquals(0.64, scrub.liquid().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
    }
}
