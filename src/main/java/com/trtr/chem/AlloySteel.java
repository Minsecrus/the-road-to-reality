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
    public static final double BASE_SPEED = 8.0;
    public static final double REFERENCE_HARDNESS = 7.5;

    /** 铬钒弹簧钢的钒（51CrV4 含 0.1%～0.25%）；铬照油淬的界线。 */
    public static final double SPRING_VANADIUM_PERCENT = 0.15;
    /** 高锰钢铲头的挖掘速度，与硬质合金镐相同（为玩法选的）。 */
    public static final double MANGANESE_SPEED = 12;

    /**
     * 合金钢的几个牌号：底子耐久，乘韧性才是工具的耐久。数为玩法选：回火到紫（韧性 0.85），铬钢 1800、弹簧钢 4000、
     * 高速钢 5000；水韧过的高锰钢（碳 1.2%，韧性 0.94）8000。
     */
    public enum Grade {
        ALLOY(2118), SPRING(4706), HIGH_SPEED(5882), MANGANESE(8511);

        private final int baseDurability;

        Grade(int baseDurability) {
            this.baseDurability = baseDurability;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 牌号；不是合金钢返回 null。 */
    public static Grade grade(Mixture steel) {
        if (!isAlloySteel(steel)) return null;
        if (isHighSpeed(steel)) return Grade.HIGH_SPEED;
        if (isManganese(steel)) return Grade.MANGANESE;
        return oilHardening(steel) && vanadium(steel) >= SPRING_VANADIUM_PERCENT - 1e-9 ? Grade.SPRING : Grade.ALLOY;
    }

    /** 高锰钢（Hadfield，1882）：Mn ≥ 13%。 */
    public static boolean isManganese(Mixture steel) {
        return manganese(steel) >= HIGH_MANGANESE_PERCENT - 1e-9;
    }

    /** 高速钢在 550～600 ℃ 回火：析出碳化物，几乎不变软（二次硬化）；不到温度等于没回，过了才软下来。 */
    public static final double SECONDARY_FROM_K = 800;
    public static final double SECONDARY_TO_K = 900;
    /** 水韧过的高锰钢再烧到这里，碳化物又沿晶界析出，变脆（真实 300 ℃ 上下就开始）。 */
    public static final double MANGANESE_EMBRITTLES_K = 700;

    /** 高速钢回火到位了。 */
    public static boolean secondaryHardened(Mixture steel, IronProperties.Treatment treatment) {
        return isHighSpeed(steel) && treatment.hardened() && treatment.temperK() >= SECONDARY_FROM_K && treatment.temperK() < SECONDARY_TO_K;
    }

    /** 高锰钢从樱红淬进水里：碳化物留在奥氏体里来不及析出，又韧又不生马氏体（水韧处理）。慢冷的脆。 */
    public static boolean waterToughened(Mixture steel, IronProperties.Treatment treatment) {
        return isManganese(steel) && treatment.hardened() && treatment.temperK() < MANGANESE_EMBRITTLES_K;
    }

    /** 按牌号看待的热处理，算硬度用：铬钢油淬按水淬的幅度；高速钢的回火看上面的窗口；高锰钢淬不出马氏体。 */
    public static IronProperties.Treatment effective(Mixture steel, IronProperties.Treatment treatment) {
        if (treatment == null || !treatment.hardened()) return treatment;
        if (isManganese(steel)) return IronProperties.Treatment.NONE;
        IronProperties.Quench quench = treatment.quench() == IronProperties.Quench.OIL && oilHardening(steel)
                ? IronProperties.Quench.WATER : treatment.quench();
        int temper = treatment.temperK();
        if (isHighSpeed(steel)) {
            temper = temper < SECONDARY_FROM_K ? 0 : (int) (temper < SECONDARY_TO_K ? IronProperties.Temper.BROWN : IronProperties.Temper.GREY).fromK();
        }
        return new IronProperties.Treatment(quench, temper, treatment.coarse());
    }

    /** 按牌号看待的热处理，算韧性用。 */
    public static IronProperties.Treatment effectiveToughness(Mixture steel, IronProperties.Treatment treatment) {
        if (treatment != null && isManganese(steel)) {
            return waterToughened(steel, treatment) ? IronProperties.Treatment.NONE : new IronProperties.Treatment(IronProperties.Quench.WATER, 0);
        }
        return treatment != null && secondaryHardened(steel, treatment)
                ? new IronProperties.Treatment(IronProperties.Quench.WATER, (int) IronProperties.Temper.PURPLE.fromK()) : effective(steel, treatment);
    }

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

    /** 脱氧加的那点锰和硅，哪炉碳钢里都有；锰过 1.65、硅过 0.6 才算特意加的合金（AISI 钢号的分界）。 */
    private static final double RESIDUAL_MANGANESE = 1.65, RESIDUAL_SILICON = 0.6;

    /** 合金元素合计的重量百分数。 */
    public static double alloyPercent(Mixture steel) {
        double manganese = manganese(steel), silicon = silicon(steel);
        return chromium(steel) + nickel(steel) + tungsten(steel) + molybdenum(steel) + vanadium(steel) + (manganese > RESIDUAL_MANGANESE ? manganese : 0)
                + (silicon > RESIDUAL_SILICON ? silicon : 0);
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
        return IronProperties.hardness(IronProperties.carbonPercent(steel), effective(steel, treatment), coldWork) + hardnessBonus(steel);
    }

    /** 高锰钢受冲击的表面硬度（破碎机颚板、铲斗、岔心）；其余钢与 {@link #hardness} 相同。 */
    public static double impactHardness(Mixture steel, IronProperties.Treatment treatment, int coldWork) {
        return hardness(steel, treatment, coldWork) + (isManganese(steel) ? IMPACT_HARDENING : 0);
    }

    /** 含铬 ≥ 1%：油淬就能淬透，而且不裂。 */
    public static boolean oilHardening(Mixture steel) {
        return chromium(steel) >= CHROME_STEEL_PERCENT - 1e-9;
    }

    /** 淬裂概率：高锰钢淬不出马氏体，不裂；其余同碳钢（铬钢用油淬，本来就不裂）。 */
    public static double crackChance(Mixture steel, double carbonPercent, IronProperties.Quench quench) {
        return isManganese(steel) ? 0 : quench.crackChance(carbonPercent);
    }

    /** 韧性上的加成：Ni 3% +0.2。 */
    public static double toughnessBonus(Mixture steel) {
        return NI_TOUGHNESS * upTo(nickel(steel), NI_FULL_PERCENT);
    }

    /** 韧性：{@link IronProperties#toughness} 加镍的一项，仍限制在 0.15～1.2。 */
    public static double toughness(Mixture steel, IronProperties.Treatment treatment, boolean cold, boolean hot) {
        double base = IronProperties.toughness(effectiveToughness(steel, treatment), IronProperties.slagPercent(steel),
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

    public static int durability(Mixture steel, double toughness, double toolFactor) {
        Grade grade = grade(steel);
        return Math.max(1, (int) Math.round((grade == null ? Grade.ALLOY : grade).baseDurability * toughness * toolFactor));
    }

    public static double miningSpeed(double hardness) {
        return BASE_SPEED * (1 + 0.1 * (hardness - REFERENCE_HARDNESS));
    }

    /** 液相线（017 熔点与液相线）：1811 K，C 每 1% −90 K，至 4.3% 共晶 1420 K；P 每 1% −30 K。 */
    public static double liquidusK(Mixture steel) {
        return liquidusK(IronProperties.carbonPercent(steel)) - 30 * metalWeightPercent(steel, Element.P);
    }

    /** 只含碳的铁。 */
    public static double liquidusK(double carbonPercent) {
        return Math.max(1420, TRTRSubstances.IRON.meltK() - 90 * Math.max(0, Math.min(4.3, carbonPercent)));
    }

    private AlloySteel() {}
}
