package com.trtr.process;

import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;

/**
 * 发电机、电动机里变成热的那部分（docs/017 电阻率）。电解铜绕组共损 15%：绕组 8.7%（正比于相对电阻）、
 * 铁芯 4.3%、轴承和电刷 2%。坩埚铜（相对电阻 7）绕的机器绕组损 61%，三分之二的电变成热。
 * 硅钢片铁芯把铁损减半，电解铜绕组的机器到 87%。
 */
public final class MachineLosses {
    public static final double COPPER_LOSS = 0.087;
    public static final double CORE_LOSS = 0.043;
    public static final double FRICTION = 0.02;
    /** 再差的绕组也剩这么多。 */
    public static final double WORST = 0.1;

    /** 绕组的相对电阻；没记绕组的（旧存档的机器）按电解铜。 */
    public static double windingResistance(Mixture winding) {
        return winding.isEmpty() ? 1 : MaterialProperties.relativeResistance(winding);
    }

    /** 轴功率与电功率之间剩下的比例，0～1。 */
    public static double efficiency(double windingResistance, double coreLoss) {
        return Math.max(WORST, 1 - COPPER_LOSS * windingResistance - CORE_LOSS * coreLoss - FRICTION);
    }

    private MachineLosses() {}
}
