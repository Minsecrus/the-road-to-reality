package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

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
