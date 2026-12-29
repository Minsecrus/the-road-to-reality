package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 重力选矿（docs/012、019）：按密度分离，每种成分独立计算保留率。
 * 赤铁矿比孔雀石还重，所以淘洗去不掉铁。
 */
public final class OreDressing {
    public static final double DENSITY_CUT = 3.5;
    public static final double HEAVY_KEPT = 0.95;
    public static final double LIGHT_KEPT = 0.15;

    public static Mixture wash(Mixture ore) {
        Mixture out = Mixture.empty(Heat.AMBIENT_K);
        for (var entry : ore.asMap().entrySet()) {
            out = out.plus(entry.getKey(), entry.getValue() * keptFraction(entry.getKey()));
        }
        return out;
    }

    public static double keptFraction(Substance substance) {
        return substance.density() >= DENSITY_CUT ? HEAVY_KEPT : LIGHT_KEPT;
    }

    private OreDressing() {}
}
