package com.trtr.process;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;

/** 天然的水和可淋洗的物料（docs/016「混合物与非计量物料」）。 */
public final class Brines {
    /** 海水，每桶：NaCl 0.6、MgCl2 0.05、CaSO4 0.01。 */
    public static Solution seaWater(double milliBuckets) {
        double buckets = milliBuckets / 1000.0;
        return Solution.of(milliBuckets, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_CHLORIDE, 0.6 * buckets)
                .plus(FluidSubstances.MAGNESIUM_CHLORIDE, 0.05 * buckets)
                .plus(FluidSubstances.ANHYDRITE, 0.01 * buckets), Heat.AMBIENT_K);
    }

    /** 草木灰，每份：K2CO3 0.3、CaCO3 1.2、SiO2 0.5。 */
    public static Mixture woodAsh() {
        return Mixture.of(Heat.AMBIENT_K, FluidSubstances.POTASSIUM_CARBONATE, 0.3)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, 1.2)
                .plus(TRTRSubstances.SILICA, 0.5);
    }

    private Brines() {}
}
