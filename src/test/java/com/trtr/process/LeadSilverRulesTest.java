package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

/** 铅银锌汞模块的规则（docs/013 M3d 与 M3 支线的参考值，docs/016 的反应，docs/017 的焊料与黄铜）。 */
class LeadSilverRulesTest {
    private static final double EPS = 1e-6;

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    @Test
    void everyReactionConservesAtoms() {
        for (Reaction reaction : LeadSilverReactions.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
    }

    @Test
    void substancesMatchTheTables() {
        for (Substance substance : LeadSilverSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
        assertEquals(Substance.Phase.LIQUID, LEAD.phaseAt(700), "lead melts over a campfire");
        assertEquals(Substance.Phase.GAS, ZINC.phaseAt(1220), "zinc is a vapour where its oxide is reduced");
        assertEquals(Substance.Phase.LIQUID, MERCURY.phaseAt(293));
        assertEquals(Substance.Phase.LIQUID, BETA_BRASS.phaseAt(1300), "zinc dissolved in copper stays in the melt");
    }

    // ---- lead

    @Test
    void galenaRoastsOnlyInItsWindow() {
        Mixture ore = OreType.GALENA.composition(Ores.Grade.MEDIUM);
        LeadSmelting.Roast roast = LeadSmelting.roast(ore, 1000);
        assertEquals(8, roast.solids().amountOf(LITHARGE), EPS);
        assertEquals(0, roast.solids().amountOf(GALENA), EPS);
        assertEquals(8, roast.sulfurDioxide(), EPS, "sphalerite does not roast below 1100 K");
        assertEquals(8, LeadSmelting.leadAtoms(roast.solids()), EPS);
        assertEquals(8, LeadSmelting.roast(ore, 800).solids().amountOf(GALENA), EPS, "too cold");
        assertEquals(8, LeadSmelting.roast(ore, 1200).solids().amountOf(GALENA), EPS, "too hot: it sinters instead");
    }

    @Test
    void calamineCalcinesAndCinnabarLosesItsMercuryInAKiln() {
        LeadSmelting.Roast calamine = LeadSmelting.roast(OreType.SMITHSONITE.composition(Ores.Grade.MEDIUM), 900);
        assertEquals(6, calamine.solids().amountOf(ZINC_OXIDE), EPS);
        assertEquals(0, calamine.solids().amountOf(SMITHSONITE), EPS);
        LeadSmelting.Roast cinnabar = LeadSmelting.roast(OreType.CINNABAR.composition(Ores.Grade.MEDIUM), 900);
        assertEquals(4, cinnabar.mercury(), EPS);
        assertEquals(4, cinnabar.sulfurDioxide(), EPS);
        assertEquals(0, cinnabar.solids().amountOf(MERCURY), EPS, "an open kiln keeps none of it");
    }

    @Test
    void panRoastsAndReducesGalenaOverACampfire() {
        Mixture contents = OreType.GALENA.composition(Ores.Grade.MEDIUM).plus(TRTRSubstances.CARBON, 10);
        double sulfurDioxide = 0;
        for (int second = 0; second < 60; second++) {
            LeadSmelting.PanStep step = LeadSmelting.panStep(contents, 900);
            contents = step.contents();
            sulfurDioxide += step.gases().amountOf(TRTRSubstances.SULFUR_DIOXIDE);
        }
        assertEquals(8, contents.amountOf(LEAD), EPS);
        assertEquals(8, sulfurDioxide, EPS);
        assertEquals(0.02, LeadSmelting.panMetal(contents).amountOf(SILVER), EPS, "the silver stays in the lead");
        assertTrue(LeadSmelting.panMolten(contents, 900));
        assertFalse(LeadSmelting.panMolten(contents, 500));
        assertEquals(3, LeadSmelting.panResidue(contents).amountOf(SPHALERITE), EPS);
    }

    @Test
    void panWithoutCharcoalStopsAtLitharge() {
        Mixture contents = mix(GALENA, 2);
        for (int second = 0; second < 30; second++) contents = LeadSmelting.panStep(contents, 900).contents();
        assertEquals(2, contents.amountOf(LITHARGE), EPS);
        assertEquals(0, contents.amountOf(LEAD), EPS);
    }

    @Test
    void crucibleReducesLithargeAndRunsTheRoastReaction() {
        var registry = LeadSmelting.crucibleRegistry(TRTRReactions.crucibleRegistry());
        Mixture reduced = registry.settle(mix(LITHARGE, 8, TRTRSubstances.CARBON, 4).atTemperature(1300));
        assertEquals(8, reduced.amountOf(LEAD), EPS);
        Mixture self = registry.settle(mix(LITHARGE, 4, GALENA, 2).atTemperature(1300));
        assertEquals(6, self.amountOf(LEAD), EPS, "PbS + 2PbO -> 3Pb + SO2 needs no charcoal");
        assertEquals(0, registry.settle(mix(LITHARGE, 4, GALENA, 2).atTemperature(1000)).amountOf(LEAD), EPS);
        Mixture brass = registry.settle(mix(TRTRSubstances.COPPER, 8, ZINC, 2).atTemperature(1000));
        assertEquals(2, brass.amountOf(BETA_BRASS), EPS, "metallic zinc dissolves in copper");
        // Registering twice must not duplicate anything.
        assertEquals(registry.all().size(), LeadSmelting.crucibleRegistry(registry).all().size());
    }

    @Test
    void solderFollowsTheEutectic() {
        assertEquals(600, LeadAlloys.solderLiquidus(0), EPS);
        assertEquals(456, LeadAlloys.solderLiquidus(62), EPS);
        assertEquals(505, LeadAlloys.solderLiquidus(100), EPS);
        assertEquals(528, LeadAlloys.solderLiquidus(31), EPS);
        assertEquals(456, LeadAlloys.liquidus(mix(LEAD, 3.8, TRTRSubstances.TIN, 6.2)), EPS);
        assertEquals(600, LeadAlloys.liquidus(mix(LEAD, 10)), EPS);
        assertEquals(LeadAlloys.SILVER_MELT_K, LeadAlloys.liquidus(mix(SILVER, 10)), EPS);
        assertEquals(LeadAlloys.ZINC_MELT_K, LeadAlloys.liquidus(mix(ZINC, 10)), EPS);
    }

    @Test
    void liquidusLeavesCopperAlloysAlone() {
        for (Mixture metal : new Mixture[] {mix(TRTRSubstances.COPPER, 10), mix(TRTRSubstances.COPPER, 9, TRTRSubstances.TIN, 1),
                mix(TRTRSubstances.COPPER, 9.5, TRTRSubstances.IRON, 0.5), mix(TRTRSubstances.TIN, 10),
                mix(TRTRSubstances.COPPER, 6.11, BETA_BRASS, 3.89)}) {
            assertEquals(CopperAlloy.liquidus(metal), LeadAlloys.liquidus(metal), EPS);
        }
        assertEquals(1358 - 4 * 28, LeadAlloys.liquidus(mix(TRTRSubstances.COPPER, 4.4, BETA_BRASS, 2.8)), 0.5);
    }

    @Test
    void castingSortsTheMelt() {
        assertEquals(LeadAlloys.Cast.LEAD, LeadAlloys.classify(mix(LEAD, 10)));
        assertEquals(LeadAlloys.Cast.CRUDE_LEAD, LeadAlloys.classify(mix(LEAD, 10, SILVER, 0.025)), "silver keeps it crude");
        assertEquals(LeadAlloys.Cast.SOLDER, LeadAlloys.classify(mix(LEAD, 4, TRTRSubstances.TIN, 6)));
        assertEquals(LeadAlloys.Cast.SILVER, LeadAlloys.classify(mix(SILVER, 10)));
        assertEquals(LeadAlloys.Cast.ZINC, LeadAlloys.classify(mix(ZINC, 10)));
        assertEquals(LeadAlloys.Cast.BRASS, LeadAlloys.classify(mix(TRTRSubstances.COPPER, 6.11, BETA_BRASS, 3.89)));
        assertEquals(LeadAlloys.Cast.LIQUATION_CAKE, LeadAlloys.classify(mix(TRTRSubstances.COPPER, 6, LEAD, 4, SILVER, 0.1)));
        assertEquals(LeadAlloys.Cast.OTHER, LeadAlloys.classify(mix(TRTRSubstances.COPPER, 10)));
        assertEquals(LeadAlloys.Cast.OTHER, LeadAlloys.classify(mix(TRTRSubstances.COPPER, 9, TRTRSubstances.TIN, 1)));
    }

    // ---- cupellation

    @Test
    void cupellationLeavesTheSilver() {
        Mixture metal = mix(LEAD, 10, SILVER, 0.025);
        double absorbed = 0, fume = 0;
        int seconds = 0;
        while (!Cupellation.finished(metal) && seconds < 100) {
            Cupellation.Step step = Cupellation.step(metal, 1200, true, Cupellation.CUPEL_CAPACITY_MOL - absorbed);
            metal = step.metal();
            absorbed += step.absorbed();
            fume += step.fume();
            seconds++;
        }
        assertEquals(5, seconds);
        assertEquals(0.025, metal.amountOf(SILVER), EPS);
        assertEquals(0, metal.amountOf(LEAD), EPS);
        assertEquals(9, absorbed, EPS);
        assertEquals(10, absorbed + fume, EPS, "no lead is created or lost");
        assertEquals(9, Cupellation.spentCupel(mix(TRICALCIUM_PHOSPHATE, 4), absorbed).amountOf(LITHARGE), EPS);
    }

    @Test
    void cupellationNeedsHeatBlastAndAnUnsaturatedCupel() {
        Mixture metal = mix(LEAD, 10, SILVER, 0.025);
        assertEquals(0, Cupellation.step(metal, 1100, true, 36).oxidised(), EPS);
        assertEquals(0, Cupellation.step(metal, 1200, false, 36).oxidised(), EPS);
        assertEquals(0, Cupellation.step(metal, 1200, true, 0).oxidised(), EPS);
        assertEquals(0.9, Cupellation.step(metal, 1200, true, 0.9).absorbed(), EPS, "stops when the cupel is full");
        assertFalse(Cupellation.finished(metal));
    }

    @Test
    void silverYieldOfEveryGalenaGradeIsWithinTheDocumentedRange() {
        for (Ores.Grade grade : Ores.Grade.values()) {
            Mixture ore = OreType.GALENA.composition(grade);
            double per100 = 100 * ore.amountOf(SILVER) / ore.amountOf(GALENA);
            assertTrue(per100 >= 0.1 && per100 <= 0.5, grade + ": " + per100);
        }
    }

    // ---- zinc and brass

    @Test
    void cementationBrassIsCappedAt28Percent() {
        Mixture charge = mix(TRTRSubstances.COPPER, 10, SMITHSONITE, 6, TRTRSubstances.CARBON, 10);
        Cementation.Result fired = Cementation.fire(charge, 1250);
        assertEquals(28.0, Cementation.zincPercent(fired.metal()), 1e-6);
        assertEquals(6 - 10 * 28.0 / 72.0, fired.zincLost(), EPS, "copper takes no more; the rest escapes");
        assertEquals(10, LeadSmelting.atoms(fired.metal(), Element.CU), EPS);
        assertEquals(4, fired.residue().amountOf(TRTRSubstances.CARBON), EPS);
        assertEquals(28.0, CopperAlloy.zinc(fired.metal()), 1e-6, "the bronze module reads the same zinc content");
        assertEquals(LeadAlloys.Cast.BRASS, LeadAlloys.classify(fired.metal()));
        // A second firing with fresh calamine cannot push past the cap.
        Cementation.Result again = Cementation.fire(fired.metal().plus(SMITHSONITE, 6).plus(TRTRSubstances.CARBON, 10), 1250);
        assertEquals(28.0, Cementation.zincPercent(again.metal()), 1e-6);
    }

    @Test
    void cementationWithLittleCalamineGivesLowBrassAndNothingBelowTemperature() {
        Cementation.Result low = Cementation.fire(mix(TRTRSubstances.COPPER, 10, ZINC_OXIDE, 1, TRTRSubstances.CARBON, 10), 1250);
        assertEquals(100.0 / 11, Cementation.zincPercent(low.metal()), 1e-6);
        assertEquals(0, low.zincLost(), EPS);
        Cementation.Result cold = Cementation.fire(mix(TRTRSubstances.COPPER, 10, SMITHSONITE, 6, TRTRSubstances.CARBON, 10), 1100);
        assertEquals(0, Cementation.zincPercent(cold.metal()), EPS);
        assertEquals(6, cold.residue().amountOf(SMITHSONITE), EPS);
        Cementation.Result noCharcoal = Cementation.fire(mix(TRTRSubstances.COPPER, 10, SMITHSONITE, 6), 1250);
        assertEquals(0, Cementation.zincPercent(noCharcoal.metal()), EPS);
    }

    @Test
    void retortRecoversSixtyPercentOfTheZinc() {
        Mixture charge = OreType.SMITHSONITE.composition(Ores.Grade.MEDIUM).plus(TRTRSubstances.CARBON, 10);
        RetortRules.Result hot = RetortRules.step(charge, 1250);
        assertEquals(6 * 0.6, hot.condensate().amountOf(ZINC), EPS);
        assertEquals(6 * 0.4, hot.lost().amountOf(ZINC_OXIDE), EPS, "what leaks burns back to oxide");
        assertEquals(0, hot.residue().amountOf(ZINC_OXIDE), EPS);
        assertEquals(6, hot.lost().amountOf(TRTRSubstances.CARBON_MONOXIDE), EPS);
        RetortRules.Result cool = RetortRules.step(charge, 1150);
        assertEquals(0, cool.condensate().amountOf(ZINC), EPS, "a wood fire calcines but does not reduce");
        assertEquals(6, cool.residue().amountOf(ZINC_OXIDE), EPS);
    }

    // ---- mercury, sulfur, vitriol

    @Test
    void retortCondensesMercurySulfurAndOilOfVitriol() {
        RetortRules.Result mercury = RetortRules.step(OreType.CINNABAR.composition(Ores.Grade.MEDIUM), 900);
        assertEquals(4 * 0.9, mercury.condensate().amountOf(MERCURY), EPS);
        assertEquals(4 * 0.1, mercury.lost().amountOf(MERCURY), EPS);
        assertEquals(4, mercury.lost().amountOf(TRTRSubstances.SULFUR_DIOXIDE), EPS);
        assertEquals(0, mercury.residue().amountOf(CINNABAR), EPS);

        RetortRules.Result sulfur = RetortRules.step(OreType.PYRITE.composition(Ores.Grade.MEDIUM), 900);
        assertEquals(8 * 0.8, sulfur.condensate().amountOf(SULFUR), EPS);
        assertEquals(8, sulfur.residue().amountOf(TRTRSubstances.TROILITE), EPS);

        RetortRules.Result vitriol = RetortRules.step(mix(FERROUS_SULFATE, 4), 1000);
        assertEquals(1, vitriol.condensate().amountOf(SULFUR_TRIOXIDE), EPS, "little acid: half the trioxide escapes");
        assertEquals(2, vitriol.residue().amountOf(TRTRSubstances.HEMATITE), EPS);
        assertEquals(2, vitriol.lost().amountOf(TRTRSubstances.SULFUR_DIOXIDE), EPS);
        assertEquals(0, RetortRules.step(mix(FERROUS_SULFATE, 4), 900).condensate().totalMoles(), EPS);
    }

    @Test
    void sulfideHeapsWeatherToVitriol() {
        Mixture ore = OreType.PYRITE.composition(Ores.Grade.MEDIUM);
        Weathering.Step dry = Weathering.step(ore, false);
        assertEquals(8 * 0.05, dry.salts().amountOf(FERROUS_SULFATE), EPS);
        assertEquals(8 * 0.05, dry.acidRunoff(), EPS);
        assertEquals(8 * 0.95, dry.ore().amountOf(PYRITE), EPS);
        assertEquals(8 * 0.15, Weathering.step(ore, true).salts().amountOf(FERROUS_SULFATE), EPS, "rain triples it");
        double vitriol = 0;
        for (int tick = 0; tick < 400; tick++) {
            Weathering.Step step = Weathering.step(ore, false);
            ore = step.ore();
            vitriol += step.salts().amountOf(FERROUS_SULFATE);
        }
        assertEquals(8, vitriol, EPS, "every mole of pyrite ends as one of vitriol");
        assertEquals(0, ore.amountOf(PYRITE), EPS);
        Weathering.Step copper = Weathering.step(mix(CHALCOPYRITE, 6), false);
        assertEquals(0.3, copper.salts().amountOf(COPPER_SULFATE), EPS);
        assertEquals(0.3, copper.salts().amountOf(FERROUS_SULFATE), EPS);
    }

    // ---- chronic load

    @Test
    void chronicLoadAccumulatesCapsAndFades() {
        ChronicLoad.Kind lead = ChronicLoad.Kind.LEAD;
        double load = 0;
        for (int second = 0; second < 59; second++) load = ChronicLoad.add(lead, load, ChronicLoad.LEAD_FUME_PER_SECOND);
        assertFalse(ChronicLoad.symptomatic(lead, load));
        load = ChronicLoad.add(lead, load, ChronicLoad.LEAD_FUME_PER_SECOND);
        assertTrue(ChronicLoad.symptomatic(lead, load));
        for (int second = 0; second < 1000; second++) load = ChronicLoad.add(lead, load, 1);
        assertEquals(lead.max(), load, EPS);
        int seconds = 0;
        while (ChronicLoad.symptomatic(lead, load)) {
            load = ChronicLoad.decay(lead, load);
            seconds++;
        }
        assertEquals(601, seconds, 1, "slow to clear");
        assertEquals(0, ChronicLoad.decay(lead, 0.05), EPS);
    }
}
