package com.trtr.process;

import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 托马斯磷肥（docs/014 肥料与火药、020 恢复肥力）：碱性转炉后吹把生铁里的磷烧进石灰渣，
 * 渣里的磷酸钙每 1 mol 是一份磷肥。纯数值。
 *
 * <pre>
 * P4 + 5 O2 + 6 CaO → 2 Ca3(PO4)2
 * 每 mol P4 要 6 mol 石灰，出 2 份磷肥；石灰不够的那部分磷留在钢里（冷脆）
 * 含磷 1.8% 的托马斯生铁 100 锭：P4 8.7 mol → 石灰 52 mol、磷肥 17 份
 * 酸性衬留不住磷：一份也没有
 * </pre>
 */
public final class ThomasSlag {
    public static final double LIME_PER_P4 = 6;
    public static final double PHOSPHATE_PER_P4 = 2;

    /** 把这份生铁的磷全部赶进渣里要的石灰，mol CaO。 */
    public static double limeNeeded(Mixture pig) {
        return LIME_PER_P4 * pig.amountOf(IronworksChemistry.PHOSPHORUS);
    }

    /** 石灰给够时这份生铁能出的磷肥份数（向下取整之前）。 */
    public static double phosphateFrom(Mixture pig) {
        return PHOSPHATE_PER_P4 * pig.amountOf(IronworksChemistry.PHOSPHORUS) / Steelmaking.PHOSPHATE_PER_FERTILIZER;
    }

    /** 只加了 limeMol 石灰时能出的磷肥份数。 */
    public static double phosphateFrom(Mixture pig, double limeMol) {
        double held = Math.min(pig.amountOf(IronworksChemistry.PHOSPHORUS), Math.max(0, limeMol) / LIME_PER_P4);
        return PHOSPHATE_PER_P4 * held / Steelmaking.PHOSPHATE_PER_FERTILIZER;
    }

    /** 渣里有没有游离石灰剩下：有才说明磷都留住了。 */
    public static boolean limeToSpare(Mixture bath) {
        return bath.amountOf(TRTRSubstances.CALCIUM_OXIDE) > 1e-9;
    }

    /** 磷肥里的磷，mol P（每份 Ca3(PO4)2 两个）。 */
    public static double phosphorusIn(int pieces) {
        return 2 * pieces * Steelmaking.PHOSPHATE_PER_FERTILIZER;
    }

    private ThomasSlag() {}
}
