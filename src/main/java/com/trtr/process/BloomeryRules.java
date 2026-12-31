package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 块炼竖炉的常数与判定（docs/013 M3b 块炼铁）。纯函数；逐层求解在 {@link ShaftFurnace}。
 * 反应的温度门槛不在这里重复，取自 {@link IronChemistry} 里各条反应的条件。
 */
public final class BloomeryRules {
    // —— 炉体 ——
    /** 每格内膛装 4 层料。 */
    public static final int LAYERS_PER_CELL = 4;
    /** 有鼓风时每 20 秒下行一层。 */
    public static final int DESCENT_SECONDS = 20;
    /** 内膛 1×1，高度至多 5 格：历史上最高的块炼炉（高炉的前身）三到五米。 */
    public static final int MAX_WIDTH = 1;
    public static final int MAX_HEIGHT = 5;
    /** 一层最多 2 份炭、2 份矿、2 份熔剂；多出来的另起一层。 */
    public static final int LAYER_FUEL_PIECES = 2;
    public static final int LAYER_ORE_PIECES = 2;
    public static final int LAYER_FLUX_PIECES = 2;

    // —— 温度 ——
    /** 木炭 + 一只风箱的风口温度：FurnaceFuel.CHARCOAL 的火温加鼓风增量。 */
    public static final double TUYERE_K = FurnaceFuel.CHARCOAL.flameK() + FurnaceFuel.CHARCOAL.blastBonusK();
    public static final double EXTRA_BELLOWS_K = 50;
    public static final double MAX_TUYERE_K = 1700;
    /** 自风口向上每格降 250 K。 */
    public static final double SHAFT_GRADIENT_K = 250;
    /**
     * 冷料入炉后每 20 秒升温这么多，直到与所在那一格的煤气同温。矮炉的料来不及热透就到了风口，
     * 这是回收率随炉高变化的来源。生矿要先赶水、赶 CO2，按还原性的比例升得更慢。
     */
    public static final double BURDEN_HEATING_K = 67;
    /**
     * 冷料压炉：炉缸那一格里每 mol 炭要加热的炉料质量超过标准装料（1 炭 + 1 富矿）时，
     * 每超出一倍炉缸降 150 K。1 炭 : 2 矿即 1400 K，渣熔不开。
     */
    public static final double COLD_BURDEN_K = 150;
    /** 渣流动的下限：已经化开的渣到这个温度凝住，放不出来。 */
    public static final double SLAG_FREEZE_K = 1350;
    /** 点火预热（docs/013 操作）：点着火烧满 60 秒才算热透；熄火后凉到这个温度以下要重新预热。 */
    public static final double PREHEAT_COLD_K = 500;
    public static final int PREHEAT_SECONDS = 60;
    /** 没热透的炉子，炉缸比热透的最多低这么多（按欠的秒数线性）：头一两层料结瘤。 */
    public static final double COLD_START_K = 150;
    /** 含锰的矿（菱铁矿里的软锰矿）：炉缸里这么大份额的 MnO2 被炭还原进铁；每 mol 锰带进 1 mol 碳。 */
    public static final double MANGANESE_TO_METAL_SHARE = 0.3;
    public static final double CARBON_PER_MANGANESE = 1.0;

    /** 预热欠着时炉缸降多少度。 */
    public static double coldStartPenaltyK(int preheatedSeconds) {
        double missing = 1 - Math.max(0, Math.min(PREHEAT_SECONDS, preheatedSeconds)) / (double) PREHEAT_SECONDS;
        return COLD_START_K * missing;
    }
    /** 炉衬寿命（K·秒）：只有炉缸一格超温，按通用模型的四倍计。红砖在 1550 K 下撑 16 分钟。 */
    public static final double LINING_CAPACITY = 4 * FurnaceParams.LINING_CAPACITY;

    // —— 煤气利用（CO 占 CO + CO2 + H2O 的份额低于此值，该步还原停止）——
    public static final double CO_FLOOR_HEMATITE = 0.02;
    public static final double CO_FLOOR_MAGNETITE = 0.25;
    public static final double CO_FLOOR_WUSTITE = 0.70;

    // —— 每 20 秒，一层料里各步还原至多完成的份额（再乘矿石的还原性）——
    public static final double RATE_HEMATITE = 1.0;
    public static final double RATE_MAGNETITE = 0.8;
    public static final double RATE_WUSTITE = 0.9;
    /** 没焙烧的矿致密、带水，还原性（还原速度和升温速度）只有焙烧矿的这么多。 */
    public static final double RAW_REDUCIBILITY = 0.72;

    // —— 炉缸 ——
    /** 没被 SiO2 结合的 FeO 落到炉缸的炭床上，有这么大份额被直接还原。 */
    public static final double DIRECT_REDUCTION_SHARE = 0.41;
    /** 含 FeO 的渣流过海绵铁：每 mol 游离 FeO 烧掉这么多 mol 渗进铁里的碳。 */
    public static final double DECARB_PER_WUSTITE = 0.12;
    /**
     * 炉缸里没被石灰固定的磷，有这么大份额还原进铁里，其余留在渣里。
     * 地质模块的赤铁矿（P 为铁的 0.28 原子%）焙烧后炼出的铁含磷不到 0.1 原子%，沼铁矿（1.5 原子%）炼出的铁冷脆。
     * 没焙烧的矿里磷还是单质，全部进铁。
     */
    public static final double PHOSPHORUS_TO_METAL_SHARE = 0.15;
    /** 铁坯夹带的渣占该层渣量的份额。 */
    public static final double SLAG_ENTRAINED = 0.2;
    /** 渣和铁水积到这么多 mol 就淹到风口。 */
    public static final double SLAG_CAPACITY_MOL = 12;

    // —— 渗碳 ——
    /** 煤气的 CO 份额高于 FeO/Fe 平衡线时，每 20 秒、每 mol 金属铁吸的碳（mol，按超出平衡线的幅度线性）。 */
    public static final double CARBURISE_RATE = 0.022;
    /** 料层里的 FeO 超过铁原子的这个份额就不渗碳（FeO 把气氛钉在平衡线上）。 */
    public static final double CARBURISE_WUSTITE_GATE = 0.1;
    /** 固态铁（奥氏体）溶碳上限，质量百分数。 */
    public static final double SOLID_CARBON_LIMIT = 2.1;
    /** 生铁水含碳。 */
    public static final double PIG_CARBON_PERCENT = 4.0;
    public static final double STEEL_CARBON_PERCENT = 0.3;
    public static final double WROUGHT_CARBON_PERCENT = 0.1;
    /** 夹渣超过这个质量百分数的铁坯算结瘤的冷炉料。 */
    public static final double SCAFFOLD_SLAG_PERCENT = 55;

    // —— 标准炉料（mol/份）——
    public static final double ORE_IRON_MOL = 3.1;
    public static final double ORE_SILICA_MOL = 0.3;
    public static final double PIG_LUMP_MOL = 10;
    public static final double SLAG_LUMP_MOL = 6;

    /** 一炉的结果（docs/013 炭矿比表）。 */
    public enum Outcome {
        NONE, COLD, WROUGHT, STEELY, CAST_IRON;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 能投进炉口的东西。 */
    public enum Kind { FUEL, ORE, FLUX, METAL }

    /** 风口温度：一只风箱 1550 K，每多一只 +50 K，上限 1700 K；没有鼓风只有木炭的火温。 */
    public static double tuyereK(int bellows) {
        if (bellows <= 0) {
            return FurnaceFuel.CHARCOAL.flameK();
        }
        return Math.min(MAX_TUYERE_K, TUYERE_K + EXTRA_BELLOWS_K * (bellows - 1));
    }

    /** 第 layer 层料（自下而上，0 起）所在那一格的温度。 */
    public static double shaftK(double hearthK, int layer) {
        return Math.max(Heat.AMBIENT_K, hearthK - SHAFT_GRADIENT_K * (layer / LAYERS_PER_CELL));
    }

    /** 冷料压炉后的炉缸温度。load = 炉缸一格里每 mol 炭的炉料质量 ÷ 标准装料的值。 */
    public static double hearthK(double tuyereK, double load) {
        return tuyereK - COLD_BURDEN_K * Math.max(0, load - 1);
    }

    /** 标准装料每 mol 炭对应的炉料质量（克）。 */
    public static double referenceLoad() {
        return richHematite().totalMass() / CharcoalHeap.CHARCOAL_PIECE_MOL;
    }

    /** 铁碳合金开始全熔的温度（液相线）：纯铁 1811 K，每 1% 碳降 90 K，到共晶 4.3% 为止。 */
    public static double liquidusK(double carbonPercent) {
        return TRTRSubstances.IRON.meltK() - 90 * Math.max(0, Math.min(4.3, carbonPercent));
    }

    /** 质量百分数的含碳量对应每 mol 铁多少 mol 碳。 */
    public static double carbonPerIron(double carbonPercent) {
        return (carbonPercent / Element.C.atomicMass()) / ((100 - carbonPercent) / Element.FE.atomicMass());
    }

    public static Outcome outcome(double bloomIronMol, double bloomCarbonPercent, double bloomSlagPercent, double castIronMol) {
        if (bloomIronMol < 1e-6 && castIronMol < 1e-6) {
            return Outcome.NONE;
        }
        if (castIronMol > bloomIronMol) {
            return Outcome.CAST_IRON;
        }
        if (bloomSlagPercent > SCAFFOLD_SLAG_PERCENT) {
            return Outcome.COLD;
        }
        return bloomCarbonPercent >= STEEL_CARBON_PERCENT ? Outcome.STEELY : Outcome.WROUGHT;
    }

    // —— 炉料 ——

    /** 焙烧过的富赤铁矿：Fe2O3 1.55、SiO2 0.3（含铁 65%）。回收率参考值按它算。 */
    public static Mixture richHematite() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, ORE_IRON_MOL / 2).plus(TRTRSubstances.SILICA, ORE_SILICA_MOL);
    }

    /** 没焙烧的赤铁矿块（原版粗铁）：同上，带 0.4 mol 结合水。 */
    public static Mixture rawHematite() {
        return richHematite().plus(TRTRSubstances.WATER, 0.4);
    }

    /** 贫矿：同样的铁，三倍的脉石。 */
    public static Mixture poorHematite() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, ORE_IRON_MOL / 2).plus(TRTRSubstances.SILICA, 3 * ORE_SILICA_MOL);
    }

    /** 洗过的沼铁矿一份：针铁矿 3.1、SiO2 0.4、磷 0.0116 mol P4（磷铁比同地质模块的沼铁矿，炼出的铁冷脆）。 */
    public static Mixture bogIron() {
        return Mixture.of(Heat.AMBIENT_K, IronChemistry.GOETHITE, ORE_IRON_MOL).plus(TRTRSubstances.SILICA, 0.4)
                .plus(IronChemistry.PHOSPHORUS, 0.0375 * ORE_IRON_MOL / 10);
    }

    public static Mixture magnetiteOre() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.MAGNETITE, ORE_IRON_MOL / 3).plus(TRTRSubstances.SILICA, ORE_SILICA_MOL);
    }

    public static Mixture sideriteOre() {
        return Mixture.of(Heat.AMBIENT_K, IronChemistry.SIDERITE, ORE_IRON_MOL).plus(TRTRSubstances.SILICA, ORE_SILICA_MOL);
    }

    /** 一份熔剂石灰：十六分之一块生石灰（CaO 约 1.1 mol）。 */
    public static Mixture limeFlux() {
        return LimeRules.quicklime().scaled(1.0 / 16);
    }

    /** 一块生铁：10 mol 铁，含碳 4%。 */
    public static Mixture pigIron() {
        double carbon = carbonPerIron(PIG_CARBON_PERCENT) * PIG_LUMP_MOL;
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, PIG_LUMP_MOL - 3 * carbon).plus(IronChemistry.CEMENTITE, carbon);
    }

    private static boolean isOreMineral(Substance substance) {
        return substance.equals(TRTRSubstances.HEMATITE) || substance.equals(TRTRSubstances.MAGNETITE)
                || substance.equals(IronChemistry.GOETHITE) || substance.equals(IronChemistry.SIDERITE)
                || substance.equals(IronChemistry.WUSTITE);
    }

    private static boolean isMetallic(Substance substance) {
        return substance.equals(TRTRSubstances.IRON) || substance.equals(IronChemistry.CEMENTITE);
    }

    private static boolean isFlux(Substance substance) {
        return substance.equals(TRTRSubstances.CALCIUM_OXIDE) || substance.equals(TRTRSubstances.CALCIUM_CARBONATE);
    }

    private static double ironAtoms(Mixture mixture, java.util.function.Predicate<Substance> filter) {
        double atoms = 0;
        for (var entry : mixture.asMap().entrySet()) {
            Integer count = entry.getKey().formula().atoms().get(Element.FE);
            if (count != null && filter.test(entry.getKey())) {
                atoms += count * entry.getValue();
            }
        }
        return atoms;
    }

    /** 氧化物、氢氧化物、碳酸盐里的铁原子 mol：一份矿带进来的铁。 */
    public static double oreIronMol(Mixture mixture) {
        return ironAtoms(mixture, BloomeryRules::isOreMineral);
    }

    /** 金属铁（含渗碳体里的）的原子 mol。 */
    public static double metallicIronMol(Mixture mixture) {
        return ironAtoms(mixture, BloomeryRules::isMetallic);
    }

    /** 别的金属的矿（铜、锡、铅、锌、砷的原子数超过矿里铁的 20%）不算铁矿；铁帽里那一点孔雀石不碍事。 */
    private static boolean foreignMetal(Mixture mixture) {
        double foreign = 0;
        for (var entry : mixture.asMap().entrySet()) {
            var atoms = entry.getKey().formula().atoms();
            for (Element element : new Element[] {Element.CU, Element.SN, Element.PB, Element.ZN, Element.AS}) {
                foreign += atoms.getOrDefault(element, 0) * entry.getValue();
            }
        }
        return foreign > 1e-9 && foreign > 0.2 * (oreIronMol(mixture) + metallicIronMol(mixture));
    }

    /** 这块矿相当于几份标准炉料（按铁计，四舍五入，至少 1）。 */
    public static int portions(Mixture ore) {
        return (int) Math.max(1, Math.round(oreIronMol(ore) / ORE_IRON_MOL));
    }

    /** 整块矿石太大，要先敲成小块才能和木炭一层隔一层地装。 */
    public static boolean tooBig(Mixture piece) {
        return kindOf(piece) == Kind.ORE && portions(piece) >= 2;
    }

    /**
     * 按成分判断这份东西投进炉口算什么：炭（碳 ≥ 90% 质量）、金属（金属铁 ≥ 50%，生铁回炉）、
     * 铁矿（矿物里的铁 ≥ 25% 且不含铜锡铅锌砷）、熔剂（CaO、CaCO3 ≥ 50%）。都不是返回 null。
     */
    public static Kind kindOf(Mixture mixture) {
        double mass = mixture.totalMass();
        if (mass <= 0) {
            return null;
        }
        if (mixture.amountOf(TRTRSubstances.CARBON) * TRTRSubstances.CARBON.molarMass() >= 0.9 * mass) {
            return Kind.FUEL;
        }
        if (foreignMetal(mixture)) {
            return null;
        }
        if (metallicIronMol(mixture) * Element.FE.atomicMass() >= 0.5 * mass) {
            return Kind.METAL;
        }
        if (oreIronMol(mixture) * Element.FE.atomicMass() >= 0.25 * mass) {
            return Kind.ORE;
        }
        if (mixture.filter(BloomeryRules::isFlux).totalMass() >= 0.5 * mass) {
            return Kind.FLUX;
        }
        return null;
    }

    public static boolean isIronOre(Mixture mixture) {
        return kindOf(mixture) == Kind.ORE;
    }

    /**
     * 没焙烧的份额（按铁计）：针铁矿、菱铁矿、磁铁矿里的铁算生矿；带结合水的整份算生矿。
     */
    public static double rawFraction(Mixture ore) {
        return rawFraction(ore, true);
    }

    /** lump 为假：磨细的料，磁铁矿不算生矿（粒细，煤气进得去）。 */
    public static double rawFraction(Mixture ore, boolean lump) {
        double iron = oreIronMol(ore);
        if (iron <= 0) {
            return 0;
        }
        if (ore.amountOf(TRTRSubstances.WATER) >= 0.05 * iron) {
            return 1;
        }
        double raw = ironAtoms(ore, substance -> substance.equals(IronChemistry.GOETHITE)
                || substance.equals(IronChemistry.SIDERITE) || (lump && substance.equals(TRTRSubstances.MAGNETITE)));
        return Math.min(1, raw / iron);
    }

    /** 磨细的料（碎矿、精矿）的还原性。 */
    public static double groundReducibility(Mixture ore) {
        return 1 - (1 - RAW_REDUCIBILITY) * rawFraction(ore, false);
    }

    /** 矿石的还原性：焙烧矿 1，生矿 {@link #RAW_REDUCIBILITY}。 */
    public static double reducibility(Mixture ore) {
        return 1 - (1 - RAW_REDUCIBILITY) * rawFraction(ore);
    }

    /** 焙烧要的窑温：四条焙烧反应里门槛最高的一条（磁铁矿氧化）。docs/013 的陶窑 900 K 够。 */
    public static final double ROAST_K = IronChemistry.MAGNETITE_ROASTING.condition().minTempK();

    private static final ReactionRegistry ROASTING = IronChemistry.roastingRegistry();
    private static final ReactionRegistry CALCINING = IronChemistry.calciningRegistry();
    private static final double EXCESS_AIR_MOL = 1.0e6;

    /**
     * 陶窑焙烧（氧化气氛）：赶走水和 CO2，低价铁氧化成赤铁矿。门槛见各反应的条件；
     * 结合水与针铁矿的水同一个门槛。磷氧化成 P2O5 留在焙砂里，不随烟气走。
     */
    public static Mixture roast(Mixture ore, double temperatureK) {
        return roast(ore, temperatureK, ROASTING);
    }

    /** 碎粒的焙烧：磁铁矿留着不动，其余同 {@link #roast}。 */
    public static Mixture calcine(Mixture ore, double temperatureK) {
        return roast(ore, temperatureK, CALCINING);
    }

    private static Mixture roast(Mixture ore, double temperatureK, ReactionRegistry reactions) {
        Mixture hot = ore.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL);
        boolean dried = temperatureK >= IronChemistry.GOETHITE_DEHYDRATION.condition().minTempK();
        return reactions.settle(hot).filter(substance -> !substance.equals(TRTRSubstances.OXYGEN)
                && !substance.equals(TRTRSubstances.CARBON_DIOXIDE)
                && !(dried && substance.equals(TRTRSubstances.WATER))).atTemperature(Heat.AMBIENT_K);
    }

    private BloomeryRules() {}
}
