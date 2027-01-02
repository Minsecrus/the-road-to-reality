package com.trtr.chem;

import java.util.Map;

/**
 * 铁基材料属性（docs/017 铁基、韧性、工具数值；docs/013 淬火与回火表）。纯函数。
 * C% 是碳占铁碳总量的质量百分数；P、S、Mn 是金属部分的重量百分数；渣% 是质量百分数。
 */
public final class IronProperties {
    public static final double BASE_HARDNESS = 4.5;
    public static final double ANNEALED_PER_CARBON = 1.0;
    public static final double ANNEALED_CARBON_CAP = 1.2;
    public static final double QUENCHED_PER_CARBON = 3.75;
    public static final double QUENCHED_CAP = 7.5;
    public static final double COLD_WORK_STEP = 0.1;
    public static final int COLD_WORK_LIMIT = 5;
    /** 冷锻硬化只对低于此含碳量的铁有效；到这个含碳量起算作钢。 */
    public static final double STEEL_CARBON = 0.3;
    public static final double QUENCH_CRACK_CARBON = 0.9;
    public static final double QUENCH_CRACK_CHANCE = 0.25;
    public static final double MIN_TOUGHNESS = 0.15;
    public static final double MAX_TOUGHNESS = 1.2;

    /** 淬火介质（docs/013）：硬化幅度系数、淬裂概率倍数。 */
    public enum Quench {
        AIR(0.0, 0), OIL(0.85, 0), WATER(1.0, 1), BRINE(1.05, 2);

        private final double hardening;
        private final int crackFactor;

        Quench(double hardening, int crackFactor) {
            this.hardening = hardening;
            this.crackFactor = crackFactor;
        }

        /** 相对水淬的硬化幅度。空冷为 0（正火）。 */
        public double hardening() {
            return hardening;
        }

        /** 淬裂概率：C > 0.9% 时水 25%，盐水加倍，油和空冷不裂。 */
        public double crackChance(double carbonPercent) {
            return carbonPercent > QUENCH_CRACK_CARBON ? Math.min(1.0, QUENCH_CRACK_CHANCE * crackFactor) : 0.0;
        }

        public boolean hardens() {
            return hardening > 0;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 回火色（docs/013）：起始温度、硬度保留率、韧性。 */
    public enum Temper {
        NONE(0, 1.00, 0.3),
        PALE_YELLOW(480, 0.95, 0.5),
        BROWN(510, 0.88, 0.7),
        PURPLE(550, 0.80, 0.85),
        BLUE(570, 0.72, 1.0),
        GREY(620, 0.55, 1.0);

        private final double fromK;
        private final double retention;
        private final double toughness;

        Temper(double fromK, double retention, double toughness) {
            this.fromK = fromK;
            this.retention = retention;
            this.toughness = toughness;
        }

        /** 回火时到过的最高温度对应的氧化色。 */
        public static Temper of(double peakK) {
            Temper result = NONE;
            for (Temper temper : values()) {
                if (temper != NONE && peakK >= temper.fromK) {
                    result = temper;
                }
            }
            return result;
        }

        public double fromK() {
            return fromK;
        }

        public double retention() {
            return retention;
        }

        public double toughness() {
            return toughness;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** 灰色再往上，到奥氏体化温度为止：淬出来的硬慢慢全退掉，韧性还长一点。这一段叫调质，轴和连杆都这么做。 */
        private static final double[][] BEYOND = {{900, 0.25, 1.1}, {1040, 0.05, 1.1}};

        /** 同一条曲线，颜色只是上面的几个记号：回到 temperK，硬度留下几成（what 1），韧性是多少（what 2）。记号之间连着走。 */
        private static double curve(double temperK, int what) {
            double fromK = PALE_YELLOW.fromK - 60, from = what == 1 ? NONE.retention : NONE.toughness; // below this nothing has begun to happen
            if (temperK <= fromK) return from;
            for (int i = 1; i < values().length + BEYOND.length; i++) {
                double[] next = i < values().length ? new double[] {values()[i].fromK, values()[i].retention, values()[i].toughness} : BEYOND[i - values().length];
                if (temperK <= next[0]) return from + (next[what] - from) * (temperK - fromK) / (next[0] - fromK);
                fromK = next[0];
                from = next[what];
            }
            return from;
        }

        public static double retention(double temperK) {
            return curve(temperK, 1);
        }

        public static double toughness(double temperK) {
            return curve(temperK, 2);
        }
    }

    /**
     * 热处理状态：淬火介质（null 或 AIR 表示空冷，没淬硬）、回火到过的最高温度，和晶粒粗了没有。
     *
     * @param coarse 烧得太热、渗碳渗得太久，晶粒长大了：又脆又不经疲劳。重新烧到樱红再空冷，晶粒就重新长细，这就是正火
     */
    public record Treatment(Quench quench, int temperK, boolean coarse) {
        public static final Treatment NONE = new Treatment(Quench.AIR, 0);
        /** 没淬过，晶粒粗大。 */
        public static final Treatment OVERHEATED = new Treatment(Quench.AIR, 0, true);

        public Treatment(Quench quench, int temperK) {
            this(quench, temperK, false);
        }

        public Treatment {
            quench = quench == null ? Quench.AIR : quench;
            temperK = quench.hardens() ? Math.max(0, temperK) : 0;
        }

        public boolean hardened() {
            return quench.hardens();
        }

        public Temper temper() {
            return hardened() ? Temper.of(temperK) : Temper.NONE;
        }

        /** 淬硬件再受热：记录到过的最高温度。 */
        public Treatment heatedTo(double temperatureK) {
            return hardened() && temperatureK > temperK ? new Treatment(quench, (int) Math.floor(temperatureK), coarse) : this;
        }
    }

    /** 材料族（docs/017 工具数值表）。 */
    public enum Family {
        WROUGHT_IRON(350, 6.0, 4.5), STEEL(700, 7.0, 7.0);

        private final int baseDurability;
        private final double baseSpeed;
        private final double referenceHardness;

        Family(int baseDurability, double baseSpeed, double referenceHardness) {
            this.baseDurability = baseDurability;
            this.baseSpeed = baseSpeed;
            this.referenceHardness = referenceHardness;
        }

        public static Family of(double surfaceCarbonPercent) {
            return surfaceCarbonPercent >= STEEL_CARBON - 1e-9 ? STEEL : WROUGHT_IRON;
        }

        public int baseDurability() {
            return baseDurability;
        }

        public double baseSpeed() {
            return baseSpeed;
        }

        public double referenceHardness() {
            return referenceHardness;
        }
    }

    public static double annealedHardness(double carbonPercent) {
        return BASE_HARDNESS + ANNEALED_PER_CARBON * Math.min(Math.max(0, carbonPercent), ANNEALED_CARBON_CAP);
    }

    /** 水淬、不回火的硬度。 */
    public static double quenchedHardness(double carbonPercent) {
        return Math.min(QUENCHED_CAP, BASE_HARDNESS + QUENCHED_PER_CARBON * Math.max(0, carbonPercent));
    }

    /**
     * 硬度。未淬硬：退火硬度 + 冷锻（只对 C < 0.3% 有效，上限 5 次）。
     * 淬硬：退火硬度 + (淬火硬度 − 退火硬度) × 介质系数 × 回火保留率。
     */
    public static double hardness(double carbonPercent, Treatment treatment, int coldWork) {
        double annealed = annealedHardness(carbonPercent);
        if (treatment == null || !treatment.hardened()) {
            boolean workable = carbonPercent < STEEL_CARBON - 1e-9;
            return annealed + (workable ? COLD_WORK_STEP * Math.max(0, Math.min(COLD_WORK_LIMIT, coldWork)) : 0);
        }
        double gain = (quenchedHardness(carbonPercent) - annealed) * treatment.quench().hardening();
        return annealed + gain * Temper.retention(treatment.temperK());
    }

    /** 晶粒粗大的钢，韧性剩这么几成：没退过火的铸钢、烧过头的锻件，冲击功都只有正火以后的一半上下。 */
    public static final double COARSE_TOUGHNESS = 0.6;
    /** 芯子里碳到这么多，淬完就脆得和玻璃一样；碳少的马氏体本身就韧，所以渗碳件外面硬、里面不怕砸。 */
    private static final double BRITTLE_CARBON = 0.6;

    /** 热处理给出的韧性；没淬硬、晶粒又细的铁为 1。coreCarbon 是芯部含碳。 */
    public static double temperToughness(Treatment treatment, double coreCarbon) {
        if (treatment == null) return 1;
        double grain = treatment.coarse() ? COARSE_TOUGHNESS : 1, tempered = treatment.hardened() ? Temper.toughness(treatment.temperK()) : 1;
        return grain * (tempered >= 1 ? tempered : 1 - (1 - tempered) * Math.clamp(coreCarbon / BRITTLE_CARBON, 0, 1));
    }

    /**
     * 一件轴、齿轮、弹簧来回弯着用，扛得住的劲是正火中碳钢的几倍。疲劳极限大致是抗拉强度的一半，强度跟着表面的硬度走；
     * 硬度一级差一倍压痕硬度，疲劳极限长得慢一点。
     */
    public static double endurance(double surfaceHardness) {
        return Math.pow(2, 0.8 * (surfaceHardness - annealedHardness(0.4)));
    }

    /**
     * 韧性（docs/017）。cold：是否在寒冷处使用（冷脆才生效）；hot：是否在锻造温度下（热脆才生效）。
     */
    public static double toughness(Treatment treatment, double slagPercent, double phosphorusPercent,
            double sulfurPercent, double manganesePercent, double carbonPercent, boolean cold, boolean hot) {
        double toughness = temperToughness(treatment, carbonPercent)
                * (1 - 0.02 * Math.max(0, slagPercent))
                * (cold ? 1 - 2 * Math.max(0, phosphorusPercent - COLD_SHORT_PERCENT) : 1)
                * (hot ? 1 - hotShortness(sulfurPercent, manganesePercent) : 1)
                * (1 - 0.3 * Math.max(0, carbonPercent - 1.0));
        return Math.max(MIN_TOUGHNESS, Math.min(MAX_TOUGHNESS, toughness));
    }

    /** 磷比这多，冷的时候就发脆，重量 %。 */
    public static final double COLD_SHORT_PERCENT = 0.1;

    /** 硫比这多，烧红了一锤就裂，重量 %；锰把硫拴住，锰多就容得下多一点。 */
    public static double hotShortPercent(double manganesePercent) {
        return 0.05 + 0.05 * manganesePercent;
    }

    /** 热脆：每一锤的锻裂概率 = 4 × max(0, S% − 0.05 − 0.05 × Mn%)，至多 1。 */
    public static double hotShortness(double sulfurPercent, double manganesePercent) {
        return Math.max(0, Math.min(1, 4 * Math.max(0, sulfurPercent - hotShortPercent(manganesePercent))));
    }

    /** 韧性里磷的那一项：1 − 2 × max(0, P% − 0.1)，不低于 0。寒冷处的断裂只看它。 */
    public static double coldShortFactor(double phosphorusPercent) {
        return Math.max(0, Math.min(1, 1 - 2 * Math.max(0, phosphorusPercent - COLD_SHORT_PERCENT)));
    }

    /** 冷脆：寒冷处每次使用的断裂概率 = (1 − τ) ÷ 10。 */
    public static double coldBreakChance(double coldToughness) {
        return Math.max(0, 1 - coldToughness) / 10.0;
    }

    public static int durability(Family family, double toughness, double toolFactor) {
        return Math.max(1, (int) Math.round(family.baseDurability() * toughness * toolFactor));
    }

    /** 挖掘速度 = 族基础速度 × (1 + 0.1 × (H − 族基准))。 */
    public static double miningSpeed(Family family, double hardness) {
        return family.baseSpeed() * (1 + 0.1 * (hardness - family.referenceHardness()));
    }

    /** 断口描述（docs/017 成色与断口描述表），返回语言键后缀。 */
    public static String appearance(double carbonPercent, Treatment treatment, double slagPercent, double phosphorusPercent) {
        if (treatment != null && treatment.hardened() && treatment.temper() == Temper.NONE) {
            return "glassy";
        }
        if (treatment != null && treatment.coarse()) {
            return "overheated";
        }
        if (phosphorusPercent > 0.1) {
            return "coarse";
        }
        if (slagPercent > 5) {
            return "slaggy";
        }
        return carbonPercent >= STEEL_CARBON - 1e-9 ? "steel" : "fibrous";
    }

    // —— 从成分读数 ——

    /** 渣相：含氧的物质（硅酸盐、氧化物）。其余算金属部分。 */
    public static boolean isSlag(Substance substance) {
        var atoms = substance.formula().atoms();
        return atoms.containsKey(Element.O) || atoms.containsKey(Element.CA); // calcium sulfide and carbide float too
    }

    public static Mixture metalPart(Mixture mixture) {
        return mixture.filter(substance -> !isSlag(substance));
    }

    /** 渣占总质量的百分数。 */
    public static double slagPercent(Mixture mixture) {
        double total = mixture.totalMass();
        return total <= 0 ? 0 : 100.0 * mixture.filter(IronProperties::isSlag).totalMass() / total;
    }

    /** 把渣量调到占总质量的给定百分数（只减不增金属）。 */
    public static Mixture withSlagPercent(Mixture mixture, double percent) {
        Mixture metal = metalPart(mixture);
        Mixture slag = mixture.filter(IronProperties::isSlag);
        double slagMass = slag.totalMass();
        if (slagMass <= 0 || percent >= 100) {
            return mixture;
        }
        double wanted = metal.totalMass() * percent / (100.0 - percent);
        return metal.plusAll(slag.scaled(Math.max(0, wanted / slagMass)));
    }

    private static double elementMass(Mixture mixture, Element element) {
        double mass = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            Integer count = entry.getKey().formula().atoms().get(element);
            if (count != null) {
                mass += count * entry.getValue() * element.atomicMass();
            }
        }
        return mass;
    }

    /** 金属部分里的铁原子 mol。 */
    public static double ironMol(Mixture mixture) {
        return elementMass(metalPart(mixture), Element.FE) / Element.FE.atomicMass();
    }

    /** 碳占铁碳总量的质量百分数，只看金属部分。 */
    public static double carbonPercent(Mixture mixture) {
        Mixture metal = metalPart(mixture);
        double carbon = elementMass(metal, Element.C);
        double iron = elementMass(metal, Element.FE);
        return carbon + iron <= 0 ? 0 : 100.0 * carbon / (carbon + iron);
    }

    /** 把金属部分的含碳量调到给定质量百分数（增减单质碳）。 */
    public static Mixture withCarbonPercent(Mixture mixture, double percent) {
        Mixture metal = metalPart(mixture);
        double iron = elementMass(metal, Element.FE);
        double current = elementMass(metal, Element.C);
        double wanted = iron * percent / (100.0 - percent);
        double deltaMol = (wanted - current) / Element.C.atomicMass();
        double free = mixture.amountOf(TRTRSubstances.CARBON);
        return mixture.plus(TRTRSubstances.CARBON, Math.max(-free, deltaMol));
    }

    /** 某元素占金属部分全部原子的百分数。 */
    public static double metalWeightPercent(Mixture mixture, Element element) {
        return metalPart(mixture).weightPercent(element);
    }

    private IronProperties() {}
}
