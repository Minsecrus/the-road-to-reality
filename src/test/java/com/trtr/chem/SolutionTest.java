package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 溶液的派生量、溶解度表、气体容积（docs/018「溶液」「气体」，014 计量）。 */
class SolutionTest {
    @Test
    void concentrationIsMolesPerLitreOfClearLiquor() {
        Solution acid = Solution.of(1000, HYDROCHLORIC_ACID, 0.1);
        assertEquals(0.1, acid.concentration(HYDROCHLORIC_ACID), 1e-9, "dissolved gas takes no volume");
        Solution brine = Solution.of(1000, SODIUM_CHLORIDE, 1.0);
        assertEquals(1000 + 58.44 / 2.16, brine.volumeMb(), 0.05);
        assertEquals(1.0 / (brine.volumeMb() / 1000), brine.concentration(SODIUM_CHLORIDE), 1e-9);
    }

    @Test
    void densityRisesWithDissolvedSalt() {
        assertEquals(1.0, Solution.water(500).density(), 1e-9);
        Solution saturated = Solution.of(100, SODIUM_CHLORIDE, 36 / SODIUM_CHLORIDE.molarMass());
        assertEquals(1.165, saturated.density(), 0.01);
        Solution oilOfVitriol = Solution.of(0, SULFURIC_ACID, 1);
        assertEquals(1.83, oilOfVitriol.density(), 1e-6);
    }

    @Test
    void strongAcidsAndBasesIoniseCompletely() {
        assertEquals(7, Solution.water(1000).pH(), 1e-9);
        assertEquals(1, Solution.of(1000, HYDROCHLORIC_ACID, 0.1).pH(), 1e-6);
        assertEquals(1, Solution.of(1000, SULFURIC_ACID, 0.05).pH(), 0.01, "two protons each");
        assertEquals(12, Solution.of(1000, SODIUM_HYDROXIDE, 0.01).pH(), 0.01);
        assertEquals(7, Solution.of(1000, POTASSIUM_CARBONATE, 1).pH(), 1e-9, "weak bases are ignored");
        assertEquals(0, Solution.of(100, HYDROCHLORIC_ACID, 1).pH(), 1e-9, "clamped to 0..14");
        Solution half = Solution.of(1000, HYDROCHLORIC_ACID, 0.1).plusSolute(SODIUM_HYDROXIDE, 0.1);
        assertEquals(7, half.pH(), 1e-9, "equal acid and base cancel");
    }

    @Test
    void concentratedSulfuricStartsAtSeventyEightPercent() {
        double acidGrams = SULFURIC_ACID.molarMass();
        assertTrue(Solution.of(acidGrams * 22 / 78 - 0.01, SULFURIC_ACID, 1).isConcentratedSulfuric());
        assertFalse(Solution.of(acidGrams * 22 / 78 + 0.5, SULFURIC_ACID, 1).isConcentratedSulfuric());
        assertEquals(0.5, Solution.of(acidGrams, SULFURIC_ACID, 1).massFraction(SULFURIC_ACID), 1e-9);
    }

    @Test
    void aPortionCarriesEverythingInProportion() {
        Solution slurry = Solution.of(800, SODIUM_CHLORIDE, 2)
                .withSuspended(Mixture.of(293, TRTRSubstances.CALCIUM_CARBONATE, 1)).atTemperature(350);
        Solution quarter = slurry.portion(slurry.volumeMb() / 4);
        assertEquals(200, quarter.waterMb(), 1e-6);
        assertEquals(0.5, quarter.solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        assertEquals(0.25, quarter.suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9);
        assertEquals(350, quarter.temperatureK(), 1e-9);
        assertEquals(slurry.volumeMb(), slurry.portion(1e9).volumeMb(), 1e-9, "never more than there is");
    }

    @Test
    void solubilityTableMatchesTheDesignDocument() {
        Map<Substance, double[]> table = Map.of(
                POTASSIUM_NITRATE, new double[] {32, 246}, SODIUM_CHLORIDE, new double[] {36, 39},
                COPPER_SULFATE, new double[] {21, 75}, SODIUM_CARBONATE, new double[] {22, 45},
                ALUM, new double[] {6, 150}, TRTRSubstances.CALCIUM_HYDROXIDE, new double[] {0.17, 0.08},
                ANHYDRITE, new double[] {0.2, 0.2}, SODIUM_BICARBONATE, new double[] {10, 10});
        table.forEach((substance, values) -> {
            assertEquals(values[0], Solubility.gramsPer100g(substance, 293), 1e-9, substance.id());
            assertEquals(values[1], Solubility.gramsPer100g(substance, 373), 1e-9, substance.id());
        });
        assertEquals((32 + 246) / 2.0, Solubility.gramsPer100g(POTASSIUM_NITRATE, 333), 1e-9, "linear in between");
        assertEquals(32, Solubility.gramsPer100g(POTASSIUM_NITRATE, 250), 1e-9, "flat below 293 K");
        assertEquals(0, Solubility.gramsPer100g(TRTRSubstances.CALCIUM_CARBONATE, 293), 1e-9, "limestone is insoluble");
        assertTrue(Double.isInfinite(Solubility.gramsPer100g(SULFURIC_ACID, 293)), "acids are miscible");
        assertEquals(36.0 * 10 / SODIUM_CHLORIDE.molarMass(), Solubility.maxMoles(SODIUM_CHLORIDE, 1000, 293), 1e-9);
        assertEquals(1000, Solubility.waterToDissolve(SODIUM_CHLORIDE, 360 / SODIUM_CHLORIDE.molarMass(), 293), 1e-6);
    }

    @Test
    void oneBlockOfGasHolderTakesFortyMolesAtOneAtmosphere() {
        GasMixture holder = GasMixture.empty(1).plus(TRTRSubstances.CARBON_DIOXIDE, 40);
        assertEquals(1.0, holder.pressureAtm(), 1e-9);
        assertEquals(0, holder.room(1.0), 1e-9);
        assertEquals(40, holder.room(2.0), 1e-9);
        GasMixture big = new GasMixture(Mixture.of(293, CHLORINE, 30).plus(NITROGEN, 90), 6, 293);
        assertEquals(0.5, big.pressureAtm(), 1e-9);
        assertEquals(5, big.concentration(CHLORINE), 1e-9);
        Mixture taken = big.take(12);
        assertEquals(3, taken.amountOf(CHLORINE), 1e-9);
        assertEquals(108, big.minus(taken).moles(), 1e-9);
        assertEquals(2.0, new GasMixture(Mixture.of(586, NITROGEN, 40), 1, 586).pressureAtm(), 1e-9, "hot gas presses harder");
    }

    @Test
    void everyAqueousReactionConservesAtoms() {
        for (Reaction reaction : FluidReactions.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
        for (Substance substance : FluidSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
    }

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }
}
