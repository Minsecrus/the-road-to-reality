package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.ChemWorksReactions;
import com.trtr.chem.Element;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 硫酸的方法（docs/014 M4b「硫酸」）：炉气、钟罩、铅室的硝耗、浓度上限、接触法的窗口与中毒。 */
class AcidRulesTest {
    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void everyChemWorksReactionIsBalanced() {
        ChemWorksReactions.all().forEach(reaction ->
                assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id()));
    }

    @Test
    void sulfurBurnsCleanAndPyriteCarriesArsenic() {
        Mixture sulfur = Mixture.of(Heat.AMBIENT_K, LeadSilverSubstances.SULFUR, 5);
        AcidRules.Burn cold = AcidRules.burnStep(sulfur, 500);
        assertTrue(cold.gas().isEmpty(), "below ignition nothing burns");
        AcidRules.Burn burn = AcidRules.burnStep(sulfur, 600);
        assertEquals(1, burn.gas().amountOf(TRTRSubstances.SULFUR_DIOXIDE), 1e-9);
        assertEquals(0, burn.gas().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-9, "sulfur gas is clean");

        Mixture pyrite = Mixture.of(Heat.AMBIENT_K, LeadSilverSubstances.PYRITE, 2);
        AcidRules.Burn roast = AcidRules.burnStep(pyrite, 900);
        assertEquals(1, roast.gas().amountOf(TRTRSubstances.SULFUR_DIOXIDE), 1e-9, "0.5 FeS2 a second gives 1 SO2");
        assertEquals(0.5 * AcidRules.ARSENIC_PER_PYRITE, roast.gas().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-9);
        assertEquals(0.25, roast.residue().amountOf(TRTRSubstances.HEMATITE), 1e-9, "iron red stays in the furnace");
    }

    @Test
    void chamberNitreConsumptionDropsTenfoldWithBothTowers() {
        Solution water = Solution.water(1000);
        AcidRules.Chamber bare = AcidRules.chamberStep(water, 2, 10, false, false);
        assertEquals(2, bare.acidMadeMol(), 1e-9);
        assertEquals(0.2, bare.nitreUsedMol(), 1e-9, "0.1 mol of nitre per mol of acid");
        assertEquals(0.2, bare.noxLostMol(), 1e-9, "the nitrogen leaves as brown smoke");

        AcidRules.Chamber towers = AcidRules.chamberStep(water, 2, 10, true, true);
        assertEquals(0.02, towers.nitreUsedMol(), 1e-9, "with Glover and Gay-Lussac towers 0.01 per mol");
        AcidRules.Chamber gloverOnly = AcidRules.chamberStep(water, 2, 10, true, false);
        assertEquals(0.2, gloverOnly.nitreUsedMol(), 1e-9, "one tower alone does not close the loop");
    }

    @Test
    void chamberAcidStopsAtSixtyFivePercent() {
        Solution acid = Solution.water(1000);
        double madeTotal = 0;
        for (int i = 0; i < 400; i++) {
            AcidRules.Chamber step = AcidRules.chamberStep(acid, 2, 1000, true, true);
            acid = step.acid();
            madeTotal += step.acidMadeMol();
        }
        assertEquals(AcidRules.CHAMBER_ACID_FRACTION, acid.massFraction(FluidSubstances.SULFURIC_ACID), 1e-6,
                "chamber acid caps at 65%");
        assertFalse(acid.isConcentratedSulfuric(), "65% is still dilute for the corrosion table");
        AcidRules.Chamber stalled = AcidRules.chamberStep(acid, 2, 1000, true, true);
        assertEquals(0, stalled.acidMadeMol(), 1e-9, "a full-strength chamber makes no more");
        assertTrue(madeTotal > 10, "the chamber made a real quantity first");
    }

    @Test
    void chamberNeedsNitre() {
        AcidRules.Chamber starved = AcidRules.chamberStep(Solution.water(1000), 2, 0, false, false);
        assertEquals(0, starved.acidMadeMol(), 1e-9, "no nitre, no nitrous carrier, no acid");
    }

    @Test
    void leadHoldsChamberAcidButNotConcentrated() {
        Solution chamberAcid = AcidRules.acidOfFraction(5, 0.65);
        assertEquals(MaterialCompatibility.Rating.OK,
                MaterialCompatibility.rating(MaterialCompatibility.Material.LEAD, chamberAcid), "65% acid in a lead pan is safe");
        Solution strong = AcidRules.acidOfFraction(5, 0.80);
        assertEquals(MaterialCompatibility.Rating.FAIL,
                MaterialCompatibility.rating(MaterialCompatibility.Material.LEAD, strong), "past 78% the lead is eaten");
        assertEquals(MaterialCompatibility.Rating.OK,
                MaterialCompatibility.rating(MaterialCompatibility.Material.GLAZED, strong), "a glazed still takes over");
    }

    @Test
    void contactWindowIsSevenToNineHundred() {
        assertEquals(0, AcidRules.contactStep(2, 650, 1.0), 1e-9, "below 700 K the catalyst is too slow");
        assertEquals(0, AcidRules.contactStep(2, 950, 1.0), 1e-9, "above 900 K the equilibrium turns against SO3");
        assertEquals(2, AcidRules.contactStep(5, 800, 1.0), 1e-9, "in the window it converts at full rate");
    }

    @Test
    void platinumPoisonsForGoodAndVanadiumShrugsItOff() {
        assertEquals(1.0, AcidRules.platinumActivity(0), 1e-9);
        assertEquals(0.75, AcidRules.platinumActivity(5), 1e-9, "5 mol of arsenic cost a quarter of the activity");
        assertEquals(0, AcidRules.platinumActivity(25), 1e-9, "20 mol kill the gauze");
        assertEquals(1.4, AcidRules.contactStep(5, 800, AcidRules.VANADIUM_ACTIVITY), 1e-9,
                "vanadium runs at 70% whatever has passed");
    }

    @Test
    void bellJarNumbersAreSmallAndDilute() {
        assertEquals(2, AcidRules.BELL_ACID_MOL, 1e-9);
        Solution acid = AcidRules.diluteAcid(AcidRules.BELL_MIN_WATER_MB, AcidRules.BELL_ACID_MOL);
        assertTrue(acid.massFraction(FluidSubstances.SULFURIC_ACID) < 0.5, "bell jar acid is experiment-scale and dilute");
    }
}
