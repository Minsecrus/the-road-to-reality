package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumReactions;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 石油的规则：裂化守恒、分馏按沸点切、泥浆压井喷、油田确定性、煤油和润滑油的判定。 */
class PetroleumRulesTest {

    @Test
    void crackingAndDesulfurizationConserveAtoms() {
        for (Reaction reaction : PetroleumReactions.ALL) {
            Mixture charge = Mixture.empty(Math.min(reaction.condition().maxTempK(), reaction.condition().minTempK() + 1));
            for (var reactant : reaction.reactants().entrySet()) {
                charge = charge.plus(reactant.getKey(), reactant.getValue() * 2.0);
            }
            if (reaction.condition().catalyst() != null) charge = charge.plus(reaction.condition().catalyst(), 0.5);
            Reaction.Result result = reaction.solve(charge);
            assertTrue(result.occurred(), reaction.id());
            Atoms.assertConserved(Atoms.of(charge), Atoms.of(result.output()), reaction.id());
        }
    }

    @Test
    void fractionationCutsByBoilingPointAndLosesNothing() {
        PetroleumRules.Field field = new PetroleumRules.Field(PetroleumRules.Character.PARAFFINIC, 0.105, 0.5, 0.01, 0.2);
        Mixture crude = field.crude(40, Heat.AMBIENT_K).plusAll(field.gas(40, Heat.AMBIENT_K));
        Solution pot = Solution.of(200, crude, Heat.AMBIENT_K).atTemperature(700);
        int trays = 6;
        FractionatingTower.Split split = FractionatingTower.step(pot, 700, trays, 1e9, 2500);
        // 守恒：釜 + 各板 + 塔顶 = 进料
        Atoms after = Atoms.of(split.bottoms(), split.overhead());
        for (Mixture cut : split.trays()) after.add(cut);
        Atoms.assertConserved(Atoms.of(pot), after, "fractionation");
        // 塔顶只有比顶板还轻的气，溶解气一定在那里
        assertTrue(split.overhead().amountOf(PetroleumSubstances.METHANE) > 0, "methane overhead");
        assertEquals(0, split.overhead().amountOf(Oils.DODECANE), 1e-9, "kerosene must not escape at the top");
        // 沥青不挥发，留在釜底
        assertTrue(split.bottoms().solutes().amountOf(PetroleumSubstances.BITUMEN) > 0, "bitumen stays");
        // 每块板只收沸点落在自己温度带里的东西：汽油段在煤油段上面
        int octaneTray = trayOf(split, Oils.OCTANE);
        int keroseneTray = trayOf(split, Oils.DODECANE);
        int dieselTray = trayOf(split, Oils.HEXADECANE);
        assertTrue(octaneTray > keroseneTray, "petrol above kerosene");
        assertTrue(keroseneTray > dieselTray, "kerosene above gas oil");
        // 硫（苯并噻吩，494 K）和煤油（489 K）落在同一块板上：塔分不走它，这是加氢脱硫的理由
        assertEquals(keroseneTray, trayOf(split, PetroleumSubstances.BENZOTHIOPHENE), "sulfur rides with the kerosene");
    }

    private static int trayOf(FractionatingTower.Split split, Substance substance) {
        for (int index = 0; index < split.trays().size(); index++) {
            if (split.trays().get(index).amountOf(substance) > 1e-9) return index;
        }
        return -1;
    }

    @Test
    void mudColumnHoldsOrFailsByWeight() {
        PetroleumRules.Field gassy = new PetroleumRules.Field(PetroleumRules.Character.GAS_RICH, 0.130, 1.2, 0.004, 0.1);
        int depth = 40;
        // 清水压不住超压的气顶
        assertFalse(PetroleumRules.holdsBack(1.0, depth, gassy), "water fails");
        // 重晶石泥浆压得住：比重按 killDensity 配
        double kill = PetroleumRules.killDensity(gassy);
        assertTrue(PetroleumRules.holdsBack(kill, depth, gassy), "weighted mud holds");
        // 比重是单调的：加重晶石（4.5 g/mL）比加黏土（2.6）更顶用
        Mixture clay = Mixture.of(Heat.AMBIENT_K, com.trtr.chem.TRTRSubstances.KAOLINITE, 2);
        Mixture barite = Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LateChemSubstances.BARITE, 2);
        assertTrue(PetroleumRules.mudDensity(500, barite) > PetroleumRules.mudDensity(500, clay), "barite is heavier");
        assertTrue(PetroleumRules.mudDensity(500, clay) > 1.0, "clay mud is heavier than water");
    }

    @Test
    void fieldsAreDeterministicAndTheirCrudeAddsUp() {
        PetroleumRules.Field first = PetroleumRules.field(12345, 300, -700);
        PetroleumRules.Field again = PetroleumRules.field(12345, 310, -690); // 同一片 256 格
        assertEquals(first, again, "one field, one crude");
        assertEquals(1.0, first.cuts().totalMoles(), 1e-9, "cuts add up to one mole");
        // 分离前后守恒
        Solution produced = Solution.of(100, first.crude(10, Heat.AMBIENT_K)
                .plusAll(first.gas(10, Heat.AMBIENT_K)), Heat.AMBIENT_K);
        PetroleumRules.Separated separated = PetroleumRules.separate(produced);
        Atoms.assertConserved(Atoms.of(produced),
                Atoms.of(separated.brine(), separated.gas(), separated.oil()), "separator");
        assertEquals(0, Oils.layer(separated.brine()).totalMoles(), 1e-9, "no oil in the water leg");
    }

    @Test
    void lampTellsCleanKeroseneFromSourAndOilCanTellsLube() {
        Mixture clean = Mixture.of(Heat.AMBIENT_K, Oils.DODECANE, 10);
        assertTrue(PetroleumRules.lampKerosene(clean));
        Mixture sour = clean.plus(PetroleumSubstances.BENZOTHIOPHENE, 0.1);
        assertFalse(PetroleumRules.lampKerosene(sour));
        assertTrue(PetroleumRules.sourKerosene(sour));
        assertTrue(PetroleumRules.lubricant(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ICOSANE, 5)));
        assertFalse(PetroleumRules.lubricant(clean));
    }
}
