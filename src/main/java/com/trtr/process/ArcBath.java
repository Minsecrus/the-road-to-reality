package com.trtr.process;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 电弧炉的一炉：热和化学都在 {@link FurnaceModel} 里，这里是电弧这一秒送进去多少热、烧掉多少电极，和倒出来时什么归金属。
 * 方块实体和试算（{@link SteelTrial}）都问它。
 */
public final class ArcBath {
    /** 铁水里溶得住的碳，占金属质量的比例：炼钢时钢里的碳不会浮到渣里去。 */
    public static final double DISSOLVED_CARBON = 0.02;

    /** 调温器此刻要多少瓦：把炉子连料顶到 setK 还差的热，炉壁散的也补上，不超过额定 rated。 */
    public static double wantedWatts(FurnaceModel furnace, FurnaceParams params, double rated, double setK) {
        return Math.min(rated, furnace.wantedJoules(params, setK));
    }

    public static boolean isMetal(Substance substance) {
        return substance.formula().atoms().size() == 1 && substance != TRTRSubstances.CARBON
                && substance != ElectricSubstances.GRAPHITE && substance != ElectricSubstances.PHOSPHORUS;
    }

    /** 出炉时归金属的那部分：全部金属，有铁时再带上溶在里面的碳。 */
    public static Mixture metal(Mixture all) {
        Mixture metal = all.filter(ArcBath::isMetal);
        double carbon = metal.contains(TRTRSubstances.IRON)
                ? Math.min(all.amountOf(TRTRSubstances.CARBON), DISSOLVED_CARBON * metal.totalMass() / TRTRSubstances.CARBON.molarMass()) : 0;
        return carbon > 1e-9 ? metal.plus(TRTRSubstances.CARBON, carbon) : metal;
    }

    private ArcBath() {}
}
