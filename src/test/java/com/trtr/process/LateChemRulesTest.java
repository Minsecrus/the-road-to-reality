package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Atoms;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 后期化学：桶里存数的舍入、Deacon 平衡、吸收塔的账。 */
class LateChemRulesTest {
    /** A slurry like the Bayer vat's: lye with hydroxide hanging in it, amounts that are not round numbers. */
    private static Solution slurry() {
        return Solution.of(3000, Mixture.of(293, FluidSubstances.SODIUM_HYDROXIDE, 7.0 / 3)
                        .plus(SynthesisSubstances.SODIUM_ALUMINATE, 0.0123456),
                Mixture.of(293, SynthesisSubstances.GIBBSITE, 20.0 / 7), 293.04);
    }

    @Test
    void aStoredBucketNeverHoldsMoreThanWasScooped() {
        Solution vat = slurry();
        int roundedUp = 0;
        for (double scoop = 1000; scoop > 990; scoop -= 0.37) {
            Solution taken = vat.portion(scoop);
            Solution stored = ContainerRounding.stored(taken);
            assertTrue(stored.volumeMb() <= taken.volumeMb() + 1e-9, "stored " + stored.volumeMb() + " of " + taken.volumeMb());
            assertTrue(taken.volumeMb() - stored.volumeMb() < 0.1, "and loses no more than rounding");
            // What plain nearest-rounding would have written.
            double plain = Math.round(taken.waterMb() * 100.0) / 100.0;
            if (Solution.of(plain, stored.solutes(), stored.suspended(), 293).volumeMb() > taken.volumeMb() + 1e-9) roundedUp++;
            assertEquals(taken.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE),
                    stored.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE), 0.0005 + 1e-12, "solutes to the nearest 0.001 mol");
            assertEquals(293.0, stored.temperatureK(), 1e-9);
        }
        assertTrue(roundedUp > 0, "the case the fix is for does occur in this sweep");
    }

    @Test
    void aFullBucketPoursOutCompletelyIntoAnEqualEmptyVessel() {
        double capacity = 1000;
        Solution scooped = ContainerRounding.stored(slurry().portion(capacity));
        // VesselBlock.pourOrScoop: everything goes when the vessel takes the whole volume.
        assertTrue(scooped.volumeMb() <= capacity, "fits the rack it is poured into");
        // And a sliver that does stay behind (the vessel was a hair short) does not count as contents.
        Solution sliver = scooped.scaled(0.00002);
        assertTrue(sliver.volumeMb() > 0 && !sliver.solutes().isEmpty());
        assertTrue(ContainerRounding.empty(sliver), "0.02 mB of slurry rounds to an empty bucket");
        assertFalse(ContainerRounding.empty(scooped.scaled(0.01)), "ten mB is still something");
        assertFalse(ContainerRounding.empty(Solution.of(0.2, FluidSubstances.SODIUM_HYDROXIDE, 0.01)),
                "a few drops of strong lye are still lye");
        assertTrue(ContainerRounding.empty(Solution.EMPTY));
    }

    private static Mixture deaconFeed(double hcl, double oxygen, double nitrogen) {
        return Mixture.of(700, FluidSubstances.HYDROCHLORIC_ACID, hcl).plus(TRTRSubstances.OXYGEN, oxygen).plus(FluidSubstances.NITROGEN, nitrogen);
    }

    /** 平衡求解：原子守恒，温度越高转化越少、氧越多转化越多，出口气再过一遍不再变。 */
    @Test
    void deaconConversionStopsAtEquilibrium() {
        double previous = 4;
        for (double kelvin : new double[] {650, 700, 750}) {
            Mixture feed = deaconFeed(4, 1, Deacon.NITROGEN_PER_OXYGEN);
            Deacon.Pass pass = Deacon.equilibrium(feed, kelvin);
            Atoms.assertConserved(Atoms.of(feed), Atoms.of(pass.out()), "Deacon at " + kelvin);
            assertTrue(pass.convertedHcl() > 0 && pass.convertedHcl() < previous, "hotter converts less");
            previous = pass.convertedHcl();
            assertTrue(Deacon.equilibrium(deaconFeed(4, 2, 0), kelvin).convertedHcl() > pass.convertedHcl(), "more oxygen converts more");
            assertEquals(0, Deacon.equilibrium(pass.out(), kelvin).convertedHcl(), 1e-6, "a second pass changes nothing");
        }
        assertEquals(0, Deacon.equilibrium(deaconFeed(4, 0, 3), 700).convertedHcl(), 1e-12);
    }

    /** 吸收塔：不论几段、淋水还是浓酸，进去的硫、氯都在酸里或尾气里（酸雾也算尾气）。 */
    @Test
    void theAbsorptionTowerLosesNothing() {
        Mixture gas = Mixture.of(293, FluidSubstances.SULFUR_TRIOXIDE, 1).plus(FluidSubstances.HYDROCHLORIC_ACID, 1)
                .plus(TRTRSubstances.WATER, 0.5).plus(FluidSubstances.NITROGEN, 3);
        for (Solution spray : new Solution[] {Solution.water(800), Solution.of(350, FluidSubstances.SULFURIC_ACID, 6.6),
                Solution.of(36, FluidSubstances.SULFURIC_ACID, 18), Solution.of(1000, FluidSubstances.SODIUM_HYDROXIDE, 1)}) {
            for (int segments = 0; segments <= 4; segments++) {
                Absorption.Pass pass = Absorption.pass(gas, spray, segments, FluidReactions.AQUEOUS);
                Atoms.assertConserved(Atoms.of(spray, gas), Atoms.of(pass.liquid(), pass.exhaust(), pass.escaped()),
                        segments + " segments, " + spray);
            }
        }
    }
}
