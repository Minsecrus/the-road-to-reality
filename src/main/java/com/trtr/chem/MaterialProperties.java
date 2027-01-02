package com.trtr.chem;

import java.util.EnumMap;
import java.util.Map;

/**
 * 一份料有多重、多会导热、热了胀多少、拉多大力断：全模组共用的一处，只由成分算（ADR-007，docs/017）。纯函数。
 * 各族金属的硬度、韧性和液相线在 {@link CopperAlloy}、{@link IronProperties}、{@link AlloySteel}、{@link LeadAlloys}。
 * 百分数一律是重量百分数（{@link Mixture#weightPercent}）。
 *
 * <p>元素的数取自《CRC Handbook of Chemistry and Physics》：导热 300 K，膨胀是常温到 300 ℃ 的平均。
 */
public final class MaterialProperties {
    /** 一种金属单质：导热 W/(m·K)，线膨胀 1e-6/K，抗拉强度 MPa（铸态或退火、冷拔成丝）。 */
    private record Metal(double conductivity, double expansion, double tensile, double drawn) {
        double tensile(boolean wire) {
            return wire ? drawn : tensile;
        }
    }

    private static final Map<Element, Metal> METALS = new EnumMap<>(Map.ofEntries(
            Map.entry(Element.CU, new Metal(401, 17.0, 220, 380)), Map.entry(Element.FE, new Metal(80, 12.0, 300, 400)),
            Map.entry(Element.AL, new Metal(237, 23.1, 70, 165)), Map.entry(Element.SN, new Metal(67, 22.0, 15, 15)),
            Map.entry(Element.ZN, new Metal(116, 30.2, 110, 150)), Map.entry(Element.PB, new Metal(35, 28.9, 14, 14)),
            Map.entry(Element.AG, new Metal(429, 18.9, 140, 290)), Map.entry(Element.AU, new Metal(317, 14.2, 110, 210)),
            Map.entry(Element.PT, new Metal(72, 9.0, 140, 240)), Map.entry(Element.NI, new Metal(91, 13.3, 380, 650)),
            Map.entry(Element.W, new Metal(174, 4.5, 1000, 2500)), Map.entry(Element.MO, new Metal(138, 5.1, 500, 1400)),
            Map.entry(Element.CR, new Metal(94, 6.5, 280, 280)), Map.entry(Element.MN, new Metal(8, 22.0, 500, 500)),
            Map.entry(Element.MG, new Metal(156, 26.0, 90, 200)), Map.entry(Element.TI, new Metal(22, 8.9, 240, 550))));

    /** 砖、渣、矿石这一类实心的石头，导热 W/(m·K)、膨胀 1e-6/K。疏松的由用的人按孔隙折减。 */
    private static final double STONE_CONDUCTIVITY = 1.5, STONE_EXPANSION = 8;
    /** 没有登记密度的固体按普通石头算，g/cm³。 */
    private static final double STONE_DENSITY = 2.6;

    /** 某元素占混合物的重量百分数。 */
    public static double weightPercent(Mixture mixture, Element element) {
        return mixture.weightPercent(element);
    }

    /** 实心时的体积，cm³：各成分的体积相加。 */
    public static double volumeCm3(Mixture mixture) {
        double volume = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            double density = entry.getKey().density();
            volume += entry.getKey().molarMass() * entry.getValue() / (Double.isNaN(density) ? STONE_DENSITY : density);
        }
        return volume;
    }

    /** 实心时的密度，g/cm³；空的返回 0。 */
    public static double density(Mixture mixture) {
        double volume = volumeCm3(mixture);
        return volume <= 0 ? 0 : mixture.totalMass() / volume;
    }

    /** 比热，J/(kg·K)。原子热容见 {@link Substance#heatCapacity}。 */
    public static double specificHeat(Mixture mixture) {
        double mass = mixture.totalMass();
        return mass <= 0 ? 0 : 1000 * mixture.heatCapacity() / mass;
    }

    /**
     * 导热，W/(m·K)。铜、铁里溶进杂质，电子散射多了，导电和导热一起变差（维德曼-弗兰兹定律）：铜按相对电阻折减；
     * 钢的电阻率按 9.7 + 12 Si + 5 Mn + 4 C + 5 Cr + 2 Ni（μΩ·cm，重量百分数，Bozorth），晶格另出 5。
     * 别的金属按重量摊，石头、渣、砖取一个数。
     */
    public static double conductivity(Mixture mixture) {
        if (mixture.isEmpty()) return 0;
        if (mixture.weightPercent(Element.CU) >= 50 && metallic(mixture)) return METALS.get(Element.CU).conductivity / relativeResistance(mixture);
        if (mixture.weightPercent(Element.FE) >= 50 && metallic(mixture)) {
            double resistivity = 9.7 + 12 * mixture.weightPercent(Element.SI) + 5 * mixture.weightPercent(Element.MN)
                    + 4 * mixture.weightPercent(Element.C) + 5 * mixture.weightPercent(Element.CR) + 2 * mixture.weightPercent(Element.NI);
            return 5 + 2.44 * 300 / resistivity; // L·T/ρ: 2.44e-8 W·Ω/K² over 1e-8 Ω·m
        }
        return average(mixture, Metal::conductivity, STONE_CONDUCTIVITY);
    }

    /** 线膨胀，1e-6/K，按重量摊。镍铁不照这条走（因瓦合金几乎不胀），见 vacuum.ValveRules。 */
    public static double expansion(Mixture mixture) {
        return mixture.isEmpty() ? 0 : average(mixture, Metal::expansion, STONE_EXPANSION);
    }

    /**
     * 玻璃、釉、搪瓷的线膨胀，1e-6/K，由各种氧化物按重量相加：碱多的胀得厉害，硅和硼多的几乎不胀。
     * 系数是 Winkelmann 和 Schott（1894）的体胀表（1e-7/K，每 1%），线胀是它的三分之一；他们量到 100 ℃，
     * 从常温到玻璃定住的温度平均要再多 8%。碳酸盐里的二氧化碳早跑了，不算。
     */
    public static double glassExpansion(Mixture glass) {
        double oxides = 0, sum = 0;
        for (Oxide oxide : GLASS) {
            double grams = glass.weightPercent(oxide.element) / oxide.element.atomicMass() * oxide.grams;
            oxides += grams;
            sum += grams * oxide.expansion;
        }
        return oxides <= 0 ? 0 : 1.08 * sum / oxides / 3 * 10;
    }

    /**
     * 玻璃耐急冷急热的温差上限（Hasselman 热震参数 R = σ(1 − ν) / (E · α)，K）：
     * 玻璃抗拉强度约 50 MPa、弹性模量 70 GPa、泊松比 0.22；钠钙玻璃约 60 K，硼硅玻璃约 130～150 K。
     */
    public static double glassThermalShockK(Mixture glass) {
        double alpha = glassExpansion(glass);
        return alpha <= 0 ? 0 : 50e6 * (1 - 0.22) / (70e9 * alpha * 1e-6);
    }

    /** 每 mol 元素合几克氧化物；每 1% 重量给体胀添多少，1e-7/K。 */
    private record Oxide(Element element, double grams, double expansion) {}

    private static final Oxide[] GLASS = {new Oxide(Element.SI, 60.08, 0.8), new Oxide(Element.B, 34.81, 0.1), new Oxide(Element.AL, 50.98, 5), new Oxide(Element.NA, 30.99, 10),
            new Oxide(Element.K, 47.10, 8.5), new Oxide(Element.CA, 56.08, 5), new Oxide(Element.MG, 40.30, 0.1), new Oxide(Element.PB, 223.2, 3), new Oxide(Element.ZN, 81.38, 1.8),
            new Oxide(Element.FE, 79.84, 4)};

    /** 一种纯金属的线膨胀，1e-6/K。 */
    public static double expansion(Element metal) {
        return METALS.get(metal).expansion;
    }

    /**
     * 抗拉强度，MPa。drawn：冷拔成丝，位错缠住了，硬得多。铜合金跟着硬度走，钢每 1% 碳（到 0.8%）加 650 MPa，
     * 含碳过了 2% 的是铸铁，石墨片一拉就裂，只有 150 MPa。石头和渣算不出，返回 0。
     */
    public static double tensileMPa(Mixture metal, boolean drawn) {
        if (metal.isEmpty() || !metallic(metal)) return 0;
        double base = average(metal, one -> one.tensile(drawn), 0);
        if (metal.weightPercent(Element.CU) >= 50) {
            return METALS.get(Element.CU).tensile(drawn) * CopperAlloy.hardness(metal, 0) / CopperAlloy.BASE_HARDNESS;
        }
        if (metal.weightPercent(Element.FE) < 50) return base;
        double carbon = IronProperties.carbonPercent(metal);
        return carbon > 2 ? 150 : base + 650 * Math.min(0.8, carbon);
    }

    /** 液相线，K：化得开、倒得出的最低温度。铁、铜、铅锡各按各的公式。 */
    public static double liquidus(Mixture metal) {
        return metal.weightPercent(Element.FE) >= 50 ? AlloySteel.liquidusK(metal) : LeadAlloys.liquidus(metal);
    }

    /** 大半是金属单质（或金属间的合金），不是矿石、渣和盐。 */
    private static boolean metallic(Mixture mixture) {
        double metal = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            boolean elemental = entry.getKey().formula().atoms().size() == 1;
            if (elemental) metal += entry.getKey().molarMass() * entry.getValue();
        }
        return metal >= 0.5 * mixture.totalMass();
    }

    private static double average(Mixture mixture, java.util.function.ToDoubleFunction<Metal> of, double otherwise) {
        double sum = 0;
        double mass = mixture.totalMass();
        if (mass <= 0) return otherwise;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            var atoms = entry.getKey().formula().atoms();
            Metal metal = atoms.size() == 1 ? METALS.get(atoms.keySet().iterator().next()) : null;
            sum += entry.getKey().molarMass() * entry.getValue() * (metal == null ? otherwise : of.applyAsDouble(metal));
        }
        return sum / mass;
    }

    // ---- 电阻

    /** 相对电阻（纯铜 = 1）：铝、铁、黄铜。 */
    public static final double ALUMINUM_RESISTANCE = 1.6, IRON_RESISTANCE = 6, BRASS_RESISTANCE = 4;
    /** 不知道是什么金属的导线：按含铁 1% 的坩埚铜算。 */
    public static final double UNKNOWN_RESISTANCE = 7;
    /** 杂质合计不超过这个重量百分数的铜算电解铜，电阻取 1。 */
    public static final double ELECTROLYTIC_IMPURITY_PERCENT = 0.06;
    /** 锌超过这个重量百分数的铜算黄铜。 */
    public static final double BRASS_ZINC_PERCENT = 5;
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

    /** 这份金属做成导线的相对电阻（纯铜 = 1）。 */
    public static double relativeResistance(Mixture metal) {
        if (metal.isEmpty()) return UNKNOWN_RESISTANCE;
        double copper = metal.weightPercent(Element.CU);
        if (metal.weightPercent(Element.AL) >= 50) return ALUMINUM_RESISTANCE;
        if (metal.weightPercent(Element.FE) >= 50) return IRON_RESISTANCE;
        if (copper < 50) return UNKNOWN_RESISTANCE;
        if (metal.weightPercent(Element.ZN) >= BRASS_ZINC_PERCENT) return BRASS_RESISTANCE;
        if (100 - copper <= ELECTROLYTIC_IMPURITY_PERCENT) return 1;
        double added = 0;
        for (var impurity : RESISTIVITY_PER_PERCENT.entrySet()) added += impurity.getValue() * metal.weightPercent(impurity.getKey());
        return 1 + added / COPPER_RESISTIVITY;
    }

    private MaterialProperties() {}
}
