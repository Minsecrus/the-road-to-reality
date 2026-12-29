package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import org.junit.jupiter.api.Test;

/** 后期化学补缺模块（latechem）的规则。 */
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
}
