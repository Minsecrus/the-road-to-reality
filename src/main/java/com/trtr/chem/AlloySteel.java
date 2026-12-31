package com.trtr.chem;

import static com.trtr.chem.IronProperties.metalWeightPercent;

/**
 * 合金钢（docs/017 铁基合金元素表、工具数值表的"合金钢"行；docs/014 合金钢）。纯函数。
 * {@link IronProperties} 只有碳、锰抵硫和热处理；这里加上 Cr、Ni、W、V、Si 和高锰的各项。
 * 元素含量是金属部分的重量百分数（017 的约定）。含钼 0.2% 起、又含铬 1% 的是铬钼钢，抗氢脆。
 */
public final class AlloySteel {
    public static final double MN_HARDNESS = 0.2;
    public static final double CR_HARDNESS = 0.3;
    public static final double NI_HARDNESS = 0.1;
    public static final double W_HARDNESS = 1.0;
    public static final double V_HARDNESS = 0.4;
    public static final double NI_FULL_PERCENT = 3;
    public static final double W_FULL_PERCENT = 18;
    public static final double SI_FULL_PERCENT = 3;
    public static final double NI_TOUGHNESS = 0.2;
    /** 高锰钢：表面受冲击后的加工硬化。 */
    public static final double HIGH_MANGANESE_PERCENT = 13;
    public static final double IMPACT_HARDENING = 2.0;
    /** 不锈的界线。 */
    public static final double STAINLESS_CHROMIUM_PERCENT = 13;
    /** 油淬不裂的界线；抗氢（合成塔壳体）除了这么多铬，还要 {@link #MO_CREEP_PERCENT} 的钼。 */
    public static final double CHROME_STEEL_PERCENT = 1;
    public static final double MO_HARDNESS = 0.2;
    public static final double MO_FULL_PERCENT = 0.5;
    public static final double MO_CREEP_PERCENT = 0.2;
    /** 高速钢：机床切削速度的倍数。 */
    public static final double HIGH_SPEED_FACTOR = 3;
    /** 合金元素合计到这个量才算合金钢。 */
    public static final double ALLOY_FROM_PERCENT = 1;
    /** 017 工具数值表"合金钢"行。 */
    public static final int BASE_DURABILITY = 1200;
    public static final double BASE_SPEED = 8.0;
    public static final double REFERENCE_HARDNESS = 7.5;

    public static double chromium(Mixture steel) {
        return metalWeightPercent(steel, Element.CR);
    }

    public static double nickel(Mixture steel) {
        return metalWeightPercent(steel, Element.NI);
    }

    public static double tungsten(Mixture steel) {
        return metalWeightPercent(steel, Element.W);
    }

    public static double molybdenum(Mixture steel) {
        return metalWeightPercent(steel, Element.MO);
    }

    public static double vanadium(Mixture steel) {
        return metalWeightPercent(steel, Element.V);
    }

    public static double manganese(Mixture steel) {
        return metalWeightPercent(steel, Element.MN);
    }

    public static double silicon(Mixture steel) {
        return metalWeightPercent(steel, Element.SI);
    }

    private static double upTo(double percent, double full) {
        return Math.max(0, Math.min(1, percent / full));
    }

    /** 合金元素合计的重量百分数。 */
    public static double alloyPercent(Mixture steel) {
        return chromium(steel) + nickel(steel) + tungsten(steel) + molybdenum(steel) + vanadium(steel) + manganese(steel) + silicon(steel);
    }

    public static boolean isAlloySteel(Mixture steel) {
        return IronProperties.ironMol(steel) > 0 && alloyPercent(steel) >= ALLOY_FROM_PERCENT - 1e-9;
    }

    /** 硬度的合金项：Mn 1% +0.2，Cr 1% +0.3（13% 也是 +0.3），Ni 3% +0.1，W 18% +1.0，V 1% +0.4，Mo 0.5% +0.2；未到量按比例。 */
    public static double hardnessBonus(Mixture steel) {
        return MN_HARDNESS * upTo(manganese(steel), 1) + CR_HARDNESS * upTo(chromium(steel), 1)
                + NI_HARDNESS * upTo(nickel(steel), NI_FULL_PERCENT) + W_HARDNESS * upTo(tungsten(steel), W_FULL_PERCENT)
                + V_HARDNESS * upTo(vanadium(steel), 1) + MO_HARDNESS * upTo(molybdenum(steel), MO_FULL_PERCENT);
    }

    /** 硬度 = 碳与热处理给出的硬度（铬钢油淬按水淬的幅度）+ 合金项。 */
    public static double hardness(Mixture steel, IronProperties.Treatment treatment, int coldWork) {
        IronProperties.Treatment effective = treatment;
        if (treatment != null && treatment.quench() == IronProperties.Quench.OIL && oilHardening(steel)) {
            effective = new IronProperties.Treatment(IronProperties.Quench.WATER, treatment.temperK());
        }
        return IronProperties.hardness(IronProperties.carbonPercent(steel), effective, coldWork) + hardnessBonus(steel);
    }

    /** 高锰钢受冲击的表面硬度（破碎机颚板、铲斗、岔心）；其余钢与 {@link #hardness} 相同。 */
    public static double impactHardness(Mixture steel, IronProperties.Treatment treatment, int coldWork) {
        return hardness(steel, treatment, coldWork)
                + (manganese(steel) >= HIGH_MANGANESE_PERCENT - 1e-9 ? IMPACT_HARDENING : 0);
    }

    /** 含铬 ≥ 1%：油淬就能淬透，而且不裂。 */
    public static boolean oilHardening(Mixture steel) {
        return chromium(steel) >= CHROME_STEEL_PERCENT - 1e-9;
    }

    /** 淬裂概率：铬钢用油淬，不裂；其余同碳钢。 */
    public static double crackChance(Mixture steel, IronProperties.Quench quench) {
        return quench.crackChance(IronProperties.carbonPercent(steel));
    }

    /** 韧性上的加成：Ni 3% +0.2。 */
    public static double toughnessBonus(Mixture steel) {
        return NI_TOUGHNESS * upTo(nickel(steel), NI_FULL_PERCENT);
    }

    /** 韧性：{@link IronProperties#toughness} 加镍的一项，仍限制在 0.15～1.2。 */
    public static double toughness(Mixture steel, IronProperties.Treatment treatment, boolean cold, boolean hot) {
        double base = IronProperties.toughness(treatment, IronProperties.slagPercent(steel),
                metalWeightPercent(steel, Element.P), metalWeightPercent(steel, Element.S), manganese(steel),
                IronProperties.carbonPercent(steel), cold, hot);
        return Math.max(IronProperties.MIN_TOUGHNESS, Math.min(IronProperties.MAX_TOUGHNESS, base + toughnessBonus(steel)));
    }

    /** 不锈：Cr ≥ 13%。 */
    public static boolean isStainless(Mixture steel) {
        return chromium(steel) >= STAINLESS_CHROMIUM_PERCENT - 1e-9;
    }

    /** 耐蚀表里按哪一行算：含铬 ≥ 13% 是"不锈钢"，否则"熟铁、钢"。 */
    public static com.trtr.process.MaterialCompatibility.Material corrosionClass(Mixture steel) {
        return isStainless(steel) ? com.trtr.process.MaterialCompatibility.Material.STAINLESS
                : com.trtr.process.MaterialCompatibility.Material.IRON;
    }

    /** 抗氢脆：铬钼钢（Cr ≥ 1%、Mo ≥ 0.2%）在高压热氢里不脱碳；光有铬不够。 */
    public static boolean resistsHydrogen(Mixture steel) {
        return IronProperties.ironMol(steel) > 0 && chromium(steel) >= CHROME_STEEL_PERCENT - 1e-9
                && molybdenum(steel) >= MO_CREEP_PERCENT - 1e-9;
    }

    /** 高速钢：W ≥ 18%。 */
    public static boolean isHighSpeed(Mixture steel) {
        return tungsten(steel) >= W_FULL_PERCENT - 1e-9;
    }

    /** 用这种钢做刀具时机床切削速度的倍数：高速钢 ×3，其余 ×1。机床模块查这个。 */
    public static double cuttingSpeedFactor(Mixture steel) {
        return isHighSpeed(steel) ? HIGH_SPEED_FACTOR : 1.0;
    }

    /** 硅钢片的铁芯损耗系数：Si 3% 时减半，未到量按比例。 */
    public static double coreLossFactor(Mixture steel) {
        return 1 - 0.5 * upTo(silicon(steel), SI_FULL_PERCENT);
    }

    public static int durability(double toughness, double toolFactor) {
        return Math.max(1, (int) Math.round(BASE_DURABILITY * toughness * toolFactor));
    }

    public static double miningSpeed(double hardness) {
        return BASE_SPEED * (1 + 0.1 * (hardness - REFERENCE_HARDNESS));
    }

    /** 液相线（017 熔点与液相线）：1811 K，C 每 1% −90 K，至 4.3% 共晶 1420 K；P 每 1% −30 K。 */
    public static double liquidusK(Mixture steel) {
        return Math.max(1420, 1811 - 90 * Math.min(4.3, IronProperties.carbonPercent(steel)))
                - 30 * metalWeightPercent(steel, Element.P);
    }

    private AlloySteel() {}
}
