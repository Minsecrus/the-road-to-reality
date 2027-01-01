package com.trtr.chem;

/**
 * 铜基合金的属性（docs/017 铜基公式的完整形式，docs/012 第六节）。纯函数，百分数均为重量百分数。
 * 青铜不是一种登记的材料：同一套公式，锡够 5% 就按青铜材料族取基础耐久和速度；纯铜、带铁的坏铜也走这里。
 */
public final class CopperAlloy {
    public static final double COPPER_MELT_K = TRTRSubstances.COPPER.meltK();
    public static final double BASE_HARDNESS = 3.0;
    public static final double COPPER_BASE_SPEED = 5.0;
    public static final double COPPER_FAMILY_HARDNESS = 4.0;
    public static final int COPPER_BASE_DURABILITY = 180;
    public static final double BRONZE_BASE_SPEED = 5.5;
    public static final double BRONZE_FAMILY_HARDNESS = 5.5;
    public static final int BRONZE_BASE_DURABILITY = 320;
    /** 铜够这么多就浇成铜锭，不到是粗铜。 */
    public static final double INGOT_GRADE_PERCENT = 98.0;
    /** 色泽红亮要铜够这么多。 */
    public static final double BRIGHT_PERCENT = 99.5;
    /** 锡达到这个含量就算青铜。 */
    public static final double BRONZE_MIN_TIN = 5.0;
    public static final double MIN_TOUGHNESS = 0.15;
    public static final double TIN_MELT_K = TRTRSubstances.TIN.meltK();
    public static final double TIN_HARDENING_PEAK = 25.0;
    public static final double PURE_TIN_HARDNESS = 1.5;

    public static double tin(Mixture metal) {
        return metal.weightPercent(Element.SN);
    }

    public static double arsenic(Mixture metal) {
        return metal.weightPercent(Element.AS);
    }

    public static double zinc(Mixture metal) {
        return metal.weightPercent(Element.ZN);
    }

    public static boolean isIngotGrade(Mixture metal) {
        return metal.weightPercent(Element.CU) >= INGOT_GRADE_PERCENT - 1e-9;
    }

    /** 青铜：铜为基体（≥ 50%），锡 ≥ 5%。 */
    public static boolean isBronze(Mixture metal) {
        return tin(metal) >= BRONZE_MIN_TIN - 1e-9 && metal.weightPercent(Element.CU) >= 50.0;
    }

    /**
     * 锡的硬度贡献：10% 以内每 1% +0.15，之后每 1% 再 +0.06。
     * 公式只对铜基成立：锡过 25% 后线性回落，纯锡得 1.5（锡本身的硬度），免得锡块算成硬料。
     */
    public static double tinHardening(double tinPercent) {
        if (tinPercent <= TIN_HARDENING_PEAK) {
            return 0.15 * Math.min(tinPercent, 10.0) + 0.06 * Math.max(0, tinPercent - 10.0);
        }
        double peak = 0.15 * 10.0 + 0.06 * (TIN_HARDENING_PEAK - 10.0);
        double pureTin = PURE_TIN_HARDNESS - BASE_HARDNESS;
        return peak + (pureTin - peak) * (tinPercent - TIN_HARDENING_PEAK) / (100.0 - TIN_HARDENING_PEAK);
    }

    /** 合金项：锡 + 砷（0.10/%，至 6%）+ 锌（0.04/%，至 30%）+ 铁（0.08/%，封顶 0.4）。 */
    public static double alloyHardening(Mixture metal) {
        return tinHardening(tin(metal))
                + 0.10 * Math.min(arsenic(metal), 6.0)
                + 0.04 * Math.min(zinc(metal), 30.0)
                + Math.min(0.4, 0.08 * metal.weightPercent(Element.FE));
    }

    /** H = 3.0 + 合金项 + 0.2 × 冷锻次数。 */
    public static double hardness(Mixture metal, int workHardening) {
        return BASE_HARDNESS + alloyHardening(metal) + 0.2 * workHardening;
    }

    /** 高锡青铜越来越脆：锡 ≤ 10% 可锻 5 次，15% 只有 2 次，≥ 20% 一次也不行；中间线性插值后向下取整。 */
    public static int tinWorkLimit(double tinPercent) {
        double limit;
        if (tinPercent <= 10.0) {
            limit = 5.0;
        } else if (tinPercent <= 15.0) {
            limit = 5.0 - 3.0 * (tinPercent - 10.0) / 5.0;
        } else if (tinPercent < 20.0) {
            limit = 2.0 - 2.0 * (tinPercent - 15.0) / 5.0;
        } else {
            limit = 0.0;
        }
        return (int) Math.floor(limit + 1e-9);
    }

    /** 冷锻上限：锡决定的上限 − ⌊铁% ÷ 2⌋ − ⌊硫% × 2⌋，最低 0。 */
    public static int workLimit(Mixture metal) {
        int limit = tinWorkLimit(tin(metal))
                - (int) Math.floor(metal.weightPercent(Element.FE) / 2.0 + 1e-9)
                - (int) Math.floor(metal.weightPercent(Element.S) * 2.0 + 1e-9);
        return Math.max(0, limit);
    }

    /** τ = 1 − 0.08 × max(0, Fe% − 1) − 0.25 × S% − 0.04 × max(0, Sn% − 10) − 0.05 × Pb%，最低 0.15。 */
    public static double toughness(Mixture metal) {
        double toughness = 1.0
                - 0.08 * Math.max(0, metal.weightPercent(Element.FE) - 1.0)
                - 0.25 * metal.weightPercent(Element.S)
                - 0.04 * Math.max(0, tin(metal) - 10.0)
                - 0.05 * metal.weightPercent(Element.PB);
        return Math.max(MIN_TOUGHNESS, toughness);
    }

    public static int baseDurability(Mixture metal) {
        return isBronze(metal) ? BRONZE_BASE_DURABILITY : COPPER_BASE_DURABILITY;
    }

    public static double baseSpeed(Mixture metal) {
        return isBronze(metal) ? BRONZE_BASE_SPEED : COPPER_BASE_SPEED;
    }

    public static double familyHardness(Mixture metal) {
        return isBronze(metal) ? BRONZE_FAMILY_HARDNESS : COPPER_FAMILY_HARDNESS;
    }

    /** 耐久 = 材料族基础耐久 × 韧性 × 工具系数。 */
    public static int durability(Mixture metal, double toolFactor) {
        return Math.max(1, (int) Math.round(baseDurability(metal) * toughness(metal) * toolFactor));
    }

    /** 挖掘速度 = 材料族基础速度 × (1 + 0.1 × (H − H族基准))。 */
    public static double speed(Mixture metal, int workHardening) {
        return baseSpeed(metal) * (1.0 + 0.1 * (hardness(metal, workHardening) - familyHardness(metal)));
    }

    /**
     * 液相线：纯铜 1358 K；Sn 每 1% −8 K，Zn 每 1% −4 K，As 每 1% −10 K；
     * Fe 3% 以内每 1% +3 K，之上每 1% +25 K。线性近似，下限取锡的熔点。
     */
    public static double liquidus(Mixture metal) {
        double iron = metal.weightPercent(Element.FE);
        double liquidus = COPPER_MELT_K
                - 8.0 * tin(metal) - 4.0 * zinc(metal) - 10.0 * arsenic(metal)
                + 3.0 * Math.min(iron, 3.0) + 25.0 * Math.max(0, iron - 3.0);
        return Math.max(TIN_MELT_K, liquidus);
    }

    /**
     * 成色与断口描述（docs/017），返回语言键 tooltip.trtr.copper.&lt;后缀&gt; 的后缀。
     * 缺陷（硫、铁）先于合金色；不含锡和砷的按铜的红亮、暗红、灰暗。
     */
    public static String appearance(Mixture metal) {
        double iron = metal.weightPercent(Element.FE);
        if (metal.weightPercent(Element.S) > 0.5) {
            return "sulfur";
        }
        if (iron > 3.0) {
            return "brittle";
        }
        double tin = tin(metal);
        if (tin > 15.0) {
            return "bronze_white";
        }
        if (tin > 12.0) {
            return "bronze_pale";
        }
        if (tin >= 8.0) {
            return "bronze_golden";
        }
        if (isBronze(metal)) {
            return "bronze_low";
        }
        if (arsenic(metal) >= 2.0) {
            return "arsenical";
        }
        if (iron >= 1.0) {
            return "dull";
        }
        return metal.weightPercent(Element.CU) >= BRIGHT_PERCENT - 1e-9 ? "bright" : "ruddy";
    }

    private CopperAlloy() {}
}
