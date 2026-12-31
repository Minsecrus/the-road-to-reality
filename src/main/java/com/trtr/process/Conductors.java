package com.trtr.process;

import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 导体的相对电阻（docs/017 电阻率，纯铜 = 1）与载流能力（docs/018 电：过载保护）。
 *
 * <pre>
 * 铜：每种杂质按重量百分数各加各的，见 RESISTIVITY_PER_PERCENT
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

    /** 纯铜 293 K 的电阻率，μΩ·cm。 */
    private static final double COPPER_RESISTIVITY = 1.68;
    /**
     * 溶在铜里的杂质每 1%（重量）让电阻率增加多少 μΩ·cm。铁、磷最伤导电；银、锌几乎不碍事。
     *
     * <p>每一行都核对过 ASM Specialty Handbook: Copper and Copper Alloys（2001）引言第 4 页表 3
     * “Solubility limits and electrical resistivity effects of copper alloying elements”（按重量百分数，不是原子百分数）。
     * 原表里的硫、硒、碲、氧没有录：它们在铜里几乎不溶（不到 0.003%），成了化合物夹在晶界，不按这个数添电阻。
     */
    private static final Map<Element, Double> RESISTIVITY_PER_PERCENT = Map.ofEntries(
            Map.entry(Element.P, 14.3), Map.entry(Element.FE, 10.6), Map.entry(Element.CO, 7.3), Map.entry(Element.SI, 7.0),
            Map.entry(Element.AS, 5.67), Map.entry(Element.MN, 3.37), Map.entry(Element.SB, 2.9), Map.entry(Element.AL, 2.22),
            Map.entry(Element.SN, 1.65), Map.entry(Element.NI, 1.2), Map.entry(Element.PB, 1.02), Map.entry(Element.PT, 0.635),
            Map.entry(Element.AG, 0.355), Map.entry(Element.ZN, 0.286), Map.entry(Element.AU, 0.185));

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
        double added = 0;
        for (var impurity : RESISTIVITY_PER_PERCENT.entrySet()) added += impurity.getValue() * massPercent(metal, impurity.getKey());
        return 1 + added / COPPER_RESISTIVITY;
    }

    /**
     * 过载发热，按额定电流的热量计、一秒一秒攒：超载时每秒多出（电流 ÷ 额定）² − 1，不超载就散掉。
     * 攒到这么多就断。电动机起步那一两秒三倍的电流两样都扛得住，短路当场断；熔断器总比导线先到。
     */
    public static final double WIRE_HEAT = 6;
    public static final double FUSE_HEAT = 14;

    public static double heat(double before, double amperes, double rated) {
        double load = amperes / rated;
        return Math.max(0, before + load * load - 1);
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

    /** 碰到带电裸线受的伤，半颗心：电压越高、电流越大越重；上千伏的线碰一下就要命。 */
    public static float shock(double volts, double amperes) {
        return (float) (2 + Math.min(8, amperes / 10) + Math.max(0, volts - 110) / 60);
    }

    private Conductors() {}
}
