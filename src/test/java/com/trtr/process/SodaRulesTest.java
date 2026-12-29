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
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 纯碱两条路线的「每 10 mol」场景（docs/014 M4b 纯碱表）、苛化、碳化塔的温度上限、漂白粉。 */
class SodaRulesTest {

    /** 路布兰：盐 20 + 硫酸 10 → 芒硝 10 + 盐酸 20；芒硝 10 + 煤 + 石灰石 10 → 纯碱 10 + 废渣 10。 */
    @Test
    void leblancBookNumbersPerTenMolesOfSoda() {
        // 盐饼两段
        Mixture pot = Mixture.of(370, FluidSubstances.SODIUM_CHLORIDE, SodaRules.LEBLANC_SALT_PER_10)
                .plus(FluidSubstances.SULFURIC_ACID, SodaRules.LEBLANC_SULFURIC_PER_10);
        Mixture stageOne = ChemWorksReactions.SALT_CAKE_FIRST.solve(pot).output();
        assertEquals(10, stageOne.amountOf(ChemWorksSubstances.SODIUM_BISULFATE), 1e-9);
        assertEquals(10, stageOne.amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9, "half the acid gas comes off cool");
        Mixture stageTwo = ChemWorksReactions.SALT_CAKE_SECOND.solve(stageOne.atTemperature(850)).output();
        assertEquals(10, stageTwo.amountOf(FluidSubstances.SODIUM_SULFATE), 1e-9, "20 salt and 10 acid give 10 salt cake");
        assertEquals(20, stageTwo.amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9, "and 20 of hydrochloric gas in all");

        // 黑灰炉：5 件黑灰料 = 芒硝 10、石灰石 10、炭 22.5
        Mixture charge = SodaRules.blackAshCharge().scaled(5);
        assertEquals(SodaRules.LEBLANC_LIMESTONE_PER_10, charge.amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9);
        Mixture ash = SodaRules.kilnFire(charge, 1300);
        assertEquals(10, ash.amountOf(FluidSubstances.SODIUM_CARBONATE), 1e-9, "ten moles of soda");
        assertEquals(10, ash.amountOf(ChemWorksSubstances.CALCIUM_SULFIDE), 1e-9, "and ten of stinking waste");
        assertEquals(0, ash.amountOf(ChemWorksSubstances.SODIUM_SULFIDE), 1e-9, "no half-burnt black ash");

        // 煤 12 块里 2.5 块是还原剂（20 mol C），其余烧火
        double reductantBlocks = 2 * SodaRules.LEBLANC_SULFURIC_PER_10 / SodaRules.COAL_CARBON_MOL;
        assertEquals(2.5, reductantBlocks, 1e-9);
        assertTrue(reductantBlocks < SodaRules.LEBLANC_COAL_BLOCKS_PER_10, "the rest of the 12 blocks is fuel");
    }

    /** 索尔维：盐 20、石灰石 10、补氨 0.1；CO2 一半来自石灰窑、一半从煅烧炉回来。 */
    @Test
    void solvayBookNumbersPerTenMolesOfSoda() {
        // 碳化：氨盐水 + 20 CO2
        Solution liquor = Solution.of(4000,
                Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_CHLORIDE, SodaRules.SOLVAY_SALT_PER_10)
                        .plus(FluidSubstances.AMMONIA, SodaRules.SOLVAY_SALT_PER_10), Heat.AMBIENT_K);
        double co2 = 20;
        double bicarbonate = 0;
        while (co2 > 1e-9) {
            SodaRules.Carbonation step = SodaRules.carbonate(liquor, co2);
            if (step.co2UsedMol() <= 1e-9) break;
            co2 -= step.co2UsedMol();
            liquor = step.liquor();
            bicarbonate += step.crystals().amountOf(FluidSubstances.SODIUM_BICARBONATE);
        }
        bicarbonate += liquor.solutes().amountOf(FluidSubstances.SODIUM_BICARBONATE);
        assertEquals(20, bicarbonate, 1e-6, "twenty moles of bicarbonate from twenty of salt");
        assertEquals(20, liquor.solutes().amountOf(ChemWorksSubstances.AMMONIUM_CHLORIDE), 1e-6);

        // 煅烧：20 NaHCO3 → 10 Na2CO3，CO2 回塔
        Mixture baked = SodaRules.kilnFire(Mixture.of(500, FluidSubstances.SODIUM_BICARBONATE, 20), 500);
        assertEquals(10, baked.amountOf(FluidSubstances.SODIUM_CARBONATE), 1e-9);
        Mixture returned = SodaRules.kilnGases(Mixture.of(500, FluidSubstances.SODIUM_BICARBONATE, 20), 500);
        assertEquals(10, returned.amountOf(TRTRSubstances.CARBON_DIOXIDE), 1e-9, "half the CO2 comes back from the calciner");

        // 石灰窑补上另一半
        Mixture kiln = TRTRReactions.LIME_CALCINATION.solve(
                Mixture.of(1200, TRTRSubstances.CALCIUM_CARBONATE, SodaRules.SOLVAY_LIMESTONE_PER_10)).output();
        assertEquals(10, kiln.amountOf(TRTRSubstances.CARBON_DIOXIDE), 1e-9, "ten moles of limestone give the other ten");

        // 蒸氨：20 NH4Cl + 10 Ca(OH)2 → 20 NH3
        Mixture still = ChemWorksReactions.AMMONIA_RECOVERY.solve(
                Mixture.of(360, ChemWorksSubstances.AMMONIUM_CHLORIDE, 20).plus(TRTRSubstances.CALCIUM_HYDROXIDE, 10)).output();
        assertEquals(20, still.amountOf(FluidSubstances.AMMONIA), 1e-9, "the ammonia all comes back to the absorber");
        assertEquals(10, still.amountOf(FluidSubstances.CALCIUM_CHLORIDE), 1e-9, "the waste liquor is calcium chloride");

        // 补氨 0.1：漏 0.5%
        assertEquals(SodaRules.SOLVAY_MAKEUP_AMMONIA_PER_10, 20 * SodaRules.AMMONIA_LOSS_FRACTION, 1e-9);
    }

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
    void saltCakeRunsInAHotVatThroughTheDefaultTable() {
        ChemWorksReactions.appendAqueous();
        Solution brine = Solution.of(500, Mixture.of(360, FluidSubstances.SODIUM_CHLORIDE, 4)
                .plus(FluidSubstances.SULFURIC_ACID, 2), 360);
        Solutions.Reacted reacted = Solutions.react(brine, Mixture.empty(360), FluidReactions.AQUEOUS);
        assertEquals(2, reacted.solution().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID)
                + reacted.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9, "two moles of acid gas are made");
        assertEquals(2, reacted.solution().solutes().amountOf(ChemWorksSubstances.SODIUM_BISULFATE), 1e-9);
        Distillation.Step boiled = Distillation.step(reacted.solution(), 900, 5);
        assertEquals(Math.min(5, reacted.solution().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID)),
                boiled.vapour().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9,
                "boiling drives the dissolved gas over before the water");
        Solutions.Reacted cold = Solutions.react(brine.atTemperature(300), Mixture.empty(300), FluidReactions.AQUEOUS);
        assertEquals(0, cold.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9, "below 350 K nothing happens");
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
