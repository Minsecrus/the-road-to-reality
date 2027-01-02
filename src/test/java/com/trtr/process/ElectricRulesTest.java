package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Electrolysis.Process;
import org.junit.jupiter.api.Test;

import static com.trtr.chem.ElectricSubstances.*;
import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 电解（docs/014 M4c）：每种槽前后的原子账，包括通的电超过料能用的。 */
class ElectricRulesTest {
    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    private static void assertCell(Solution bath, Electrolysis.Aqueous step, String message) {
        assertTrue(step.ran(), message);
        Atoms.assertConserved(Atoms.of(bath), Atoms.of(step.solution(), step.deposit(), step.cathodeGas(), step.anodeGas()), message);
    }

    @Test
    void everyAqueousCellConservesAtoms() {
        Solution zinc = Solution.of(1000, ZINC_SULFATE, 2);
        Solution brine = Solution.of(1000, SODIUM_CHLORIDE, 5);
        for (double electrons : new double[] {0.7, 3, 1000}) {
            Solution lye = Solution.of(1000, POTASSIUM_HYDROXIDE, 1);
            assertCell(lye, Electrolysis.water(lye, electrons), "water");
            assertCell(zinc, Electrolysis.zinc(zinc, electrons), "zinc");
            Solution dirty = zinc.plusSolute(COPPER_SULFATE, 0.05);
            assertCell(dirty, Electrolysis.zinc(dirty, electrons), "zinc from a dirty bath");
            for (Plating.Metal metal : Plating.Metal.values()) {
                Solution bath = Solution.of(1000, metal.salt(), 0.5);
                assertCell(bath, Plating.step(metal, bath, electrons), "plating " + metal);
            }
            for (Electrolysis.ChlorAlkali step : new Electrolysis.ChlorAlkali[] {
                    Electrolysis.diaphragm(brine, electrons), Electrolysis.mercury(brine, 1, electrons)}) {
                assertTrue(step.ran());
                Atoms.assertConserved(Atoms.of(brine), Atoms.of(step.brine(), step.cathodeGas(), step.anodeGas())
                        .add(SODIUM_HYDROXIDE, step.causticMol()), "chlor-alkali");
            }
        }
        assertFalse(Electrolysis.diaphragm(Electrolysis.diaphragm(brine, 1000).brine(), 1).ran(), "the diaphragm cell stops at half conversion");
    }

    /** 贱金属进溶液、贵金属进阳极泥、铜到阴极；溶液里的铜不够时也不能透支。 */
    @Test
    void copperRefiningConservesAtomsAndTheSlimeHoldsTheNobleMetals() {
        Mixture anode = mix(TRTRSubstances.COPPER, 98, TRTRSubstances.IRON, 1, ZINC, 0.5, NICKEL, 0.2, SILVER, 0.15, GOLD, 0.02,
                PLATINUM, 0.002, TRTRSubstances.CHALCOCITE, 0.03);
        for (double bathCopper : new double[] {0.9, 3}) {
            for (double electrons : new double[] {0.3, 40, 1000}) {
                Solution bath = Solution.of(4000, mix(COPPER_SULFATE, bathCopper, SULFURIC_ACID, 4), Heat.AMBIENT_K);
                Electrolysis.Refining step = Electrolysis.refineCopper(anode, bath, electrons);
                assertTrue(step.ran());
                Atoms.assertConserved(Atoms.of(bath, anode),
                        Atoms.of(step.electrolyte(), step.anode(), step.cathode(), step.slime()), "refining");
                assertTrue(step.electrolyte().solutes().amountOf(COPPER_SULFATE) >= 0);
                assertEquals(0, step.cathode().amountOf(SILVER) + step.electrolyte().solutes().amountOf(SILVER), 1e-12);
                Plating.Parted parted = Plating.partSlime(step.slime());
                Atoms.assertConserved(Atoms.of(step.slime()), Atoms.of(parted.residue(),
                        mix(SILVER, parted.silver(), GOLD, parted.gold(), PLATINUM, parted.platinum())), "parting the slime");
            }
        }
    }

    @Test
    void everyMoltenSaltCellConservesAtoms() {
        assertPot(Process.DOWNS, mix(SODIUM_CHLORIDE, 6, CALCIUM_CHLORIDE, 4), 0, SODIUM);
        assertPot(Process.MAGNESIUM_CELL, mix(MAGNESIUM_CHLORIDE, 5), 0, MAGNESIUM);
        assertPot(Process.HALL_HEROULT, mix(CRYOLITE, 10, ALUMINA, 6), 100, ALUMINUM);
        assertPot(Process.HALL_HEROULT, mix(CRYOLITE, 10, ALUMINA, 6), 2, ALUMINUM); // the carbon anode runs out first
    }

    private static void assertPot(Process process, Mixture bath, double carbon, Substance metal) {
        for (double electrons : new double[] {2, 1000}) {
            Electrolysis.Molten step = Electrolysis.molten(process, bath, carbon, process.operatingK(), electrons);
            assertTrue(step.ran() && step.carbonUsed() <= carbon + 1e-9, process.toString());
            Atoms.assertConserved(Atoms.of(bath, mix(TRTRSubstances.CARBON, step.carbonUsed())),
                    Atoms.of(step.bath(), step.gas(), mix(metal, step.metal())), process.toString());
        }
    }

    @Test
    void moltenPotTemperatureFollowsJouleHeatBalance() {
        double ambient = Heat.AMBIENT_K;
        double full = ambient, half = ambient;
        for (int second = 0; second < 600; second++) {
            full = Electrolysis.potTemperature(Process.HALL_HEROULT, full, 1.0, ambient);
            half = Electrolysis.potTemperature(Process.HALL_HEROULT, half, 0.5, ambient);
        }
        double ratedRise = Process.HALL_HEROULT.operatingK() + 50 - ambient;
        assertEquals(ambient + ratedRise, full, 0.5, "Rated current holds 50 K superheat: " + full);
        // I^2 R: halving the current quarters the Joule heat, so steady-state rise is one quarter and the bath freezes.
        assertEquals(ambient + 0.25 * ratedRise, half, 0.5, "Half current gives a quarter of the rise: " + half);
        assertTrue(half < Process.HALL_HEROULT.operatingK(), "Half current lets the pot freeze: " + half);
    }
}
