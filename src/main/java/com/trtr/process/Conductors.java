package com.trtr.process;

import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 导体的相对电阻（docs/017 电阻率，纯铜 = 1）与载流能力（docs/018 电：过载保护）。
 *
 * <pre>
 * 铜：ρ = 1 + 6 × Fe% + 5 × As% + 3 × P% + 0.3 × Sn% + 0.1 × Ag%      （质量百分数）
 * 铝 1.6，铁 6，黄铜 4
 * </pre>
 */
public final class Conductors {
    public static final double ALUMINUM = 1.6;
    public static final double IRON = 6;
    public static final double BRASS = 4;
    /** 不知道是什么金属的导线：按坩埚铜算。 */
    public static final double UNKNOWN = 7;
    /** 杂质合计不超过这个质量百分数的铜算电解铜，电阻取 1。 */
    public static final double ELECTROLYTIC_IMPURITY_PERCENT = 0.06;
    /** 锌超过这个质量百分数的铜算黄铜。 */
    public static final double BRASS_ZINC_PERCENT = 5;

    /** 每格导线的截面系数：1 欧姆·格是纯铜线的基准。 */
    public static final double WIRE_SECTION = 0.01;
    /** 导线的载流上限，A：超过就烧。 */
    public static final double WIRE_AMPACITY = 100;
    /** 母线截面是导线的 20 倍。 */
    public static final double BUSBAR_AMPACITY = 2000;
    /** 熔断器的额定电流：低于导线的载流上限，所以先断的是它。 */
    public static final double FUSE_AMPERES = 60;

    /** 混合物里某元素的质量百分数。 */
    public static double massPercent(Mixture mixture, Element element) {
        double total = mixture.totalMass();
        if (total <= 0) return 0;
        double mass = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            Integer atoms = entry.getKey().formula().atoms().get(element);
            if (atoms != null) mass += atoms * element.atomicMass() * entry.getValue();
        }
        return 100 * mass / total;
    }

    /** 这份金属做成导线的相对电阻。 */
    public static double relativeResistance(Mixture metal) {
        if (metal.isEmpty()) return UNKNOWN;
        double copper = massPercent(metal, Element.CU);
        double aluminum = massPercent(metal, Element.AL);
        double iron = massPercent(metal, Element.FE);
        if (aluminum >= 50) return ALUMINUM;
        if (iron >= 50) return IRON;
        if (copper < 50) return UNKNOWN;
        if (massPercent(metal, Element.ZN) >= BRASS_ZINC_PERCENT) return BRASS;
        if (100 - copper <= ELECTROLYTIC_IMPURITY_PERCENT) return 1;
        return 1 + 6 * iron + 5 * massPercent(metal, Element.AS) + 3 * massPercent(metal, Element.P)
                + 0.3 * massPercent(metal, Element.SN) + 0.1 * massPercent(metal, Element.AG);
    }

    /** 一格导线的电阻，欧姆。 */
    public static double wireOhm(double relativeResistance) {
        return com.trtr.network.ElectricSettlement.segmentResistance(1, relativeResistance, WIRE_SECTION);
    }

    /** 一格母线的电阻：同材料导线的 1/20。 */
    public static double busbarOhm(double relativeResistance) {
        return wireOhm(relativeResistance) * com.trtr.network.ElectricSettlement.BUSBAR_FACTOR;
    }

    /**
     * 过载时烧掉什么（docs/018：没有熔断器时过载烧毁导线）。熔断器比导线先动作：
     * 只要这一秒有熔断器过流，导线就不烧。
     */
    public enum Trip { NONE, FUSE, WIRE }

    public static Trip trip(boolean fuseOverCurrent, boolean wireOverCurrent) {
        return fuseOverCurrent ? Trip.FUSE : wireOverCurrent ? Trip.WIRE : Trip.NONE;
    }

    private Conductors() {}
}
