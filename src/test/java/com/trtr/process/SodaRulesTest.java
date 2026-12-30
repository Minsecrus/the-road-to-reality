package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.ChemWorksReactions;
import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 纯碱两条路线的「每 10 mol」场景（docs/014 M4b 纯碱表）、苛化、碳化塔的温度上限、漂白粉。 */
class SodaRulesTest {

    @Test
    void carbonationFailsAboveThreeHundredTen() {
        Solution warm = Solution.of(1000, Mixture.of(320, FluidSubstances.SODIUM_CHLORIDE, 5)
                .plus(FluidSubstances.AMMONIA, 5), 320);
        SodaRules.Carbonation step = SodaRules.carbonate(warm, 5);
        assertEquals(0, step.co2UsedMol(), 1e-9, "above 310 K no bicarbonate comes down");
    }

    @Test
    void causticizingTurnsSodaIntoLye() {
        ChemWorksReactions.appendAqueous();
        Solutions.Reacted reacted = Solutions.react(Solution.of(1000, FluidSubstances.SODIUM_CARBONATE, 2),
                Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, 2), FluidReactions.AQUEOUS);
        assertEquals(4, reacted.solution().solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE), 1e-9);
        assertTrue(reacted.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE) > 1.9, "the chalk mud is suspended");
    }

    @Test
    void saltCakeWantsADryPotNotABoilingBrine() {
        ChemWorksReactions.appendAqueous();
        Solution brine = Solution.of(500, Mixture.of(360, FluidSubstances.SODIUM_CHLORIDE, 4)
                .plus(FluidSubstances.SULFURIC_ACID, 2), 360);
        Solutions.Reacted boiling = Solutions.react(brine, Mixture.empty(360), FluidReactions.AQUEOUS);
        assertTrue(!boiling.occurred(), "boiling salt brine with dilute acid gives no acid gas");

        // 水熬干之后锅温才能过 380：浓酸浇在盐上，气体直接冒出来
        Solution dry = Solution.of(0, Mixture.of(390, FluidSubstances.SULFURIC_ACID, 2), 390);
        Solutions.Reacted hot = Solutions.react(dry, Mixture.of(390, FluidSubstances.SODIUM_CHLORIDE, 4), FluidReactions.AQUEOUS);
        assertEquals(2, hot.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9, "two moles of acid gas come off dry");
        assertEquals(2, hot.solution().suspended().amountOf(ChemWorksSubstances.SODIUM_BISULFATE)
                + hot.sediment().amountOf(ChemWorksSubstances.SODIUM_BISULFATE), 1e-9, "the bisulfate stays in the pot");
        assertEquals(2, hot.sediment().amountOf(FluidSubstances.SODIUM_CHLORIDE), 1e-9,
                "half the salt waits for the second, hotter stage");
    }

    @Test
    void weldonAndBleachingPowder() {
        ChemWorksReactions.appendAqueous();
        Solution acid = Solution.of(500, Mixture.of(340, FluidSubstances.HYDROCHLORIC_ACID, 4), 340);
        Solutions.Reacted reacted = Solutions.react(acid,
                Mixture.of(340, ChemWorksSubstances.PYROLUSITE, 1), FluidReactions.AQUEOUS);
        assertEquals(1, reacted.gas().amountOf(FluidSubstances.CHLORINE)
                + reacted.solution().solutes().amountOf(FluidSubstances.CHLORINE), 1e-6, "a mole of chlorine is made");
        assertTrue(reacted.gas().amountOf(FluidSubstances.CHLORINE) > 0.9,
                "chlorine barely dissolves: nearly all of it bubbles out");
        assertEquals(1, reacted.solution().solutes().amountOf(ChemWorksSubstances.MANGANESE_CHLORIDE), 1e-6);

        assertEquals(1, SodaRules.bleach(2, 2, 300), 1e-9, "two of lime and two of chlorine make one of bleach");
        assertEquals(0, SodaRules.bleach(2, 2, 330), 1e-9, "a hot chamber absorbs nothing");
    }

    @Test
    void fertilisersFromAcidAndAmmonia() {
        ChemWorksReactions.appendAqueous();
        // 骨灰 + 稀硫酸 → 过磷酸钙（酸先吃掉骨灰里那点白垩）
        Mixture boneAsh = Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LeadSilverSubstances.TRICALCIUM_PHOSPHATE, 1)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, 0.3);
        Solutions.Reacted reacted = Solutions.react(AcidRules.diluteAcid(1000, 2.3), boneAsh, FluidReactions.AQUEOUS);
        Mixture everywhere = reacted.solution().suspended().plusAll(reacted.sediment());
        assertEquals(1, everywhere.amountOf(ChemWorksSubstances.MONOCALCIUM_PHOSPHATE), 1e-6);
        assertEquals(0, reacted.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID), 1e-6, "the acid is all used");

        // 氨水 + 硫酸 → 硫酸铵
        Solution saturator = Solution.of(500, FluidSubstances.AMMONIA, 2);
        Solutions.Reacted salted = Solutions.react(saturator,
                Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 1), FluidReactions.AQUEOUS);
        assertEquals(1, salted.solution().solutes().amountOf(ChemWorksSubstances.AMMONIUM_SULFATE), 1e-6);
    }

    @Test
    void nitreBedDirtLeachesAndConvertsWithPotash() {
        Mixture dirt = NitreRules.nitreDirt().scaled(NitreRules.DIRT_PER_BED);
        Solutions.Separation leached = Solutions.dissolve(Solution.water(1000), dirt);
        assertEquals(2, leached.solution().solutes().amountOf(FluidSubstances.CALCIUM_NITRATE), 1e-9,
                "four lumps of nitre dirt hold two moles of calcium nitrate");
        assertEquals(6, leached.solids().amountOf(TRTRSubstances.SILICA), 1e-9, "the soil stays in the tank");

        Solutions.Reacted converted = Solutions.react(leached.solution().atTemperature(350),
                Mixture.of(350, FluidSubstances.POTASSIUM_CARBONATE, 2), FluidReactions.AQUEOUS);
        assertEquals(4, converted.solution().solutes().amountOf(FluidSubstances.POTASSIUM_NITRATE), 1e-9);
        assertTrue(converted.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE) > 1.9, "the chalk drops out");

        assertTrue(NitreRules.ripe(0, NitreRules.RIPEN_TICKS));
        assertTrue(!NitreRules.ripe(0, NitreRules.RIPEN_TICKS - 1));
    }
}
