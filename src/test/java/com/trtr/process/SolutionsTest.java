package com.trtr.process;

import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import com.trtr.chem.Atoms;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 溶液的单元操作（docs/018「溶液」）：溶解、结晶、中和、稀释、蒸馏。 */
class SolutionsTest {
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
    void anOrdinaryVesselCoolsOutDirtyCrystals() {
        Solution hot = Solutions.dissolve(Solution.water(411).atTemperature(373),
                Mixture.of(293, POTASSIUM_NITRATE, 10).plus(SODIUM_CHLORIDE, 1)).solution();
        Solutions.Separation chilled = Solutions.chill(hot, 293);
        double nitre = chilled.solids().amountOf(POTASSIUM_NITRATE);
        assertEquals(10 - Solubility.maxMoles(POTASSIUM_NITRATE, 411, 293), nitre, 1e-6, "everything above saturation");
        assertEquals(nitre / 10, chilled.solids().amountOf(SODIUM_CHLORIDE), 1e-6, "impurity comes down in proportion");
        assertEquals(hot.solutes().purityOf(POTASSIUM_NITRATE), chilled.solids().purityOf(POTASSIUM_NITRATE), 1e-6, "no purer than before");
        Solutions.Separation pond = Solutions.crystallise(hot, 293);
        assertTrue(pond.solids().purityOf(POTASSIUM_NITRATE) > chilled.solids().purityOf(POTASSIUM_NITRATE));
        assertTrue(Solutions.crystallise(Solution.of(1000, SODIUM_CHLORIDE, 1).atTemperature(373), 293).solids().isEmpty(),
                "nothing crystallises from an unsaturated liquor");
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
        assertEquals(293 + 57_000 / (salt.massG() * Solutions.SPECIFIC_HEAT), salt.temperatureK(), 1e-6);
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

    /** 各种单元操作前后的原子账，溶解、冷却、熬干、混合反应都不多不少。 */
    @Test
    void everyUnitOperationConservesAtoms() {
        Mixture solids = Mixture.of(293, POTASSIUM_NITRATE, 9).plus(SODIUM_CHLORIDE, 3).plus(GYPSUM, 0.5)
                .plus(TRTRSubstances.CALCIUM_HYDROXIDE, 0.7).plus(TRTRSubstances.IRON, 0.4);
        for (Solution liquor : new Solution[] {Solution.water(300), Brines.seaWater(900), Solution.of(500, SULFURIC_ACID, 1),
                Solution.of(400, HYDROCHLORIC_ACID, 1), Solution.of(400, POTASSIUM_CARBONATE, 1), Solution.of(400, COPPER_SULFATE, 0.6)}) {
            Atoms before = Atoms.of(liquor, solids);
            Solutions.Separation dissolved = Solutions.dissolve(liquor.atTemperature(360), solids);
            Atoms.assertConserved(before, Atoms.of(dissolved.solution(), dissolved.solids()), "dissolving in " + liquor);
            for (Solutions.Separation cooled : List.of(Solutions.chill(dissolved.solution(), 293), Solutions.crystallise(dissolved.solution(), 293))) {
                Atoms.assertConserved(Atoms.of(dissolved.solution()), Atoms.of(cooled.solution(), cooled.solids()), "cooling " + liquor);
            }
            Solutions.Evaporation dried = Solutions.evaporate(dissolved.solution(), 1e9, true);
            Atoms.assertConserved(Atoms.of(dissolved.solution()), Atoms.of(dried.solution(), dried.crystals())
                    .add(TRTRSubstances.WATER, dried.evaporatedMb() / Solution.WATER_MOLAR_MASS), "boiling down " + liquor);
            Solutions.Reacted reacted = Solutions.react(liquor, solids, FluidReactions.AQUEOUS);
            Atoms.assertConserved(before, Atoms.of(reacted.solution(), reacted.sediment(), reacted.gas()), "reacting with " + liquor);
            Solution lye = Solution.of(500, SODIUM_HYDROXIDE, 1);
            Solutions.Mixed mixed = Solutions.mix(liquor, lye, FluidReactions.AQUEOUS);
            Atoms.assertConserved(Atoms.of(liquor).add(Atoms.of(lye)), Atoms.of(mixed.solution(), mixed.gas()), "lye into " + liquor);
        }
    }

    /** 一秒里火给甑的热：火温减锅温，乘锅底接火的本事。 */
    private static double heat(double fireK, Solution pot) {
        return Math.max(0, 120 * (fireK - pot.temperatureK()));
    }

    @Test
    void theStillSeparatesByBoilingPoint() {
        Solution pot = Solution.of(180, NITRIC_ACID, 1).plusSolute(SULFURIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 0.2);
        Mixture distillate = Mixture.empty(293);
        List<String> order = new ArrayList<>();
        for (int i = 0; i < 400 && order.size() < 3; i++) {
            Distillation.Step step = Distillation.step(pot, heat(900, pot), 2500);
            pot = step.pot();
            for (var substance : step.vapour().components()) {
                if (!order.contains(substance.id())) order.add(substance.id());
            }
            distillate = distillate.plusAll(step.vapour());
        }
        assertEquals(List.of("nitric_acid", "water", "sulfuric_acid"), order, "lowest boiling point first");
        // a cooler fire takes the nitric acid and the water and leaves the oil of vitriol
        Solution second = Solution.of(180, NITRIC_ACID, 1).plusSolute(SULFURIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 0.2);
        Mixture over = Mixture.empty(293);
        for (int i = 0; i < 400; i++) {
            Distillation.Step step = Distillation.step(second, heat(500, second), 2500);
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
        Distillation.Step warm = Distillation.step(Solution.water(100), 5e3, 2500);
        assertTrue(warm.vapour().isEmpty());
        assertTrue(warm.pot().temperatureK() > 293);
        // dissolved gas is driven off first
        Distillation.Step degas = Distillation.step(Solution.of(1000, AMMONIA, 1).atTemperature(329), 6e4, 2500);
        assertEquals(1, degas.vapour().amountOf(AMMONIA), 1e-9);
        // and boiling takes its heat: a litre and more needs its 2.26 MJ
        Distillation.Step boiling = Distillation.step(Solution.water(2000).atTemperature(373), 2.2564e6, 2500);
        assertEquals(1000, boiling.vapour().amountOf(TRTRSubstances.WATER) * Solution.WATER_MOLAR_MASS, 5);
    }
}
