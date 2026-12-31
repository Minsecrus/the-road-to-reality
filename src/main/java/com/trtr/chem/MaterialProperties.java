package com.trtr.chem;

import java.util.Map;

/**
 * 材料属性由成分和加工历史算出（ADR-007，docs/017）。纯函数。
 * 百分数均为重量百分数。
 */
public final class MaterialProperties {
    public static final int COPPER_BASE_DURABILITY = 180;
    public static final double COPPER_BASE_HARDNESS = 3.0;
    public static final double COPPER_FAMILY_HARDNESS = 4.0;
    public static final double COPPER_MELT_K = 1358;
    public static final double INGOT_GRADE_PERCENT = 98.0;
    public static final double BRIGHT_PERCENT = 99.5;

    /** 某元素占混合物的重量百分数。冶金上说的“锡一成”“钨 18%”都是重量，不是原子数。 */
    public static double weightPercent(Mixture mixture, Element element) {
        double total = 0;
        double wanted = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            for (Map.Entry<Element, Integer> atom : entry.getKey().formula().atoms().entrySet()) {
                double count = atom.getValue() * entry.getValue() * atom.getKey().atomicMass();
                total += count;
                if (atom.getKey() == element) {
                    wanted += count;
                }
            }
        }
        return total == 0 ? 0 : 100.0 * wanted / total;
    }

    /** 铜基硬度：3.0 + 0.2 × 冷锻次数 + 0.08 × 铁%（铁的贡献封顶 0.4）。 */
    public static double copperHardness(Mixture metal, int workHardening) {
        return COPPER_BASE_HARDNESS + 0.2 * workHardening + Math.min(0.4, 0.08 * weightPercent(metal, Element.FE));
    }

    /** 冷锻上限：5 − ⌊铁% ÷ 2⌋ − ⌊硫% × 2⌋，最低 0。超过上限再锤即开裂。 */
    public static int copperWorkLimit(Mixture metal) {
        int limit = 5 - (int) Math.floor(weightPercent(metal, Element.FE) / 2.0 + 1e-9)
                - (int) Math.floor(weightPercent(metal, Element.S) * 2.0 + 1e-9);
        return Math.max(0, limit);
    }

    /** 韧性：1 − 0.08 × max(0, 铁% − 1) − 0.25 × 硫%，最低 0.15。 */
    public static double copperToughness(Mixture metal) {
        double toughness = 1.0 - 0.08 * Math.max(0, weightPercent(metal, Element.FE) - 1.0)
                - 0.25 * weightPercent(metal, Element.S);
        return Math.max(0.15, toughness);
    }

    /** 耐久 = 基础耐久 × 韧性 × 工具系数。 */
    public static int copperDurability(Mixture metal, double toolFactor) {
        return Math.max(1, (int) Math.round(COPPER_BASE_DURABILITY * copperToughness(metal) * toolFactor));
    }

    /** 挖掘速度系数：1 + 0.1 × (硬度 − 铜族基准 4.0)。 */
    public static float copperSpeedFactor(Mixture metal, int workHardening) {
        return (float) (1.0 + 0.1 * (copperHardness(metal, workHardening) - COPPER_FAMILY_HARDNESS));
    }

    /** 液相线：纯铜 1358 K；含铁 3% 以内每 1% +3 K，超出部分每 1% +25 K。 */
    public static double copperLiquidus(Mixture metal) {
        double iron = weightPercent(metal, Element.FE);
        return COPPER_MELT_K + 3.0 * Math.min(iron, 3.0) + 25.0 * Math.max(0, iron - 3.0);
    }

    public static boolean isIngotGrade(Mixture metal) {
        return weightPercent(metal, Element.CU) >= INGOT_GRADE_PERCENT - 1e-9;
    }

    /** 成色描述（docs/017 断口描述表），返回语言键后缀。 */
    public static String copperAppearance(Mixture metal) {
        double iron = weightPercent(metal, Element.FE);
        if (weightPercent(metal, Element.S) > 0.5) {
            return "sulfur";
        }
        if (iron > 3.0) {
            return "brittle";
        }
        if (iron >= 1.0) {
            return "dull";
        }
        // 色泽红亮要铜 ≥ 99.5%（docs/017）；差一点的（含锡、砷、锌的由 CopperAlloy 先认）只是"暗红"。
        return weightPercent(metal, Element.CU) >= BRIGHT_PERCENT - 1e-9 ? "bright" : "ruddy";
    }

    private MaterialProperties() {}
}
