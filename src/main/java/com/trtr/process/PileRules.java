package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Uranium;
import java.util.EnumMap;
import java.util.Map;

/**
 * 石墨堆和重水堆（docs/045）：天然铀、石墨慢化、气体冷却，1942 年芝加哥一号堆到科尔德霍尔电站的那一类。纯数值，不依赖 Minecraft。
 *
 * <p>能不能临界用四因子公式算：<b>k∞ = η ε p f</b>，再扣掉从表面漏走的，一格当一立方米。
 * <ul>
 * <li>p：快中子慢下来的路上躲开铀 238 共振的机会。铀太密、石墨太少，就躲不开。</li>
 * <li>f：慢下来以后被铀吃掉而不是被别的吃掉的份额。石墨太多、石墨或燃料里有杂质，就让别的吃了。</li>
 * <li>漏失：1 + M²B²，堆越小漏得越多。</li>
 * </ul>
 * 所以大小、间距、纯度三样都要对。常数按 X-10 堆（1943，1.1 英寸铀棒、8 英寸格距，k∞ ≈ 1.07）核对过。
 */
public final class PileRules {
    // ---- 中子物理常数（热中子 2200 m/s 截面，巴；Mughabghab 手册）
    /** η·ε：天然铀 1.33 × 1.03。 */
    static final double ETA_EPSILON = 1.37;
    static final double URANIUM_ABSORPTION = 7.59;
    /** 反应堆级石墨连同残余杂质和孔里的空气：AGOT 级 4～5 毫巴。 */
    static final double GRAPHITE_ABSORPTION = 0.0044;
    /** 石墨里的中子比燃料里密多少（棒中心晒不到）。 */
    static final double DISADVANTAGE = 1.8;
    /** 有效共振积分 ÷ 石墨的慢化能力 0.75 b：28 mm 金属棒 10 b，同样粗的氧化物 14 b。 */
    static final double METAL_RESONANCE = 13.3;
    static final double OXIDE_RESONANCE = 18.9;
    /** 徙动面积，m²：石墨格子约 700 cm²，重水格子约 200 cm²。 */
    static final double MIGRATION_AREA = 0.07;
    static final double HEAVY_MIGRATION_AREA = 0.02;
    /** 杂质的热中子吸收截面，巴。没列的按 1 b。 */
    private static final Map<Element, Double> ABSORPTION = new EnumMap<>(Map.ofEntries(
            Map.entry(Element.H, 0.333), Map.entry(Element.C, 0.0035), Map.entry(Element.O, 0.0002), Map.entry(Element.N, 1.9),
            Map.entry(Element.B, 767.0), Map.entry(Element.LI, 70.5), Map.entry(Element.CL, 33.5), Map.entry(Element.MN, 13.3), Map.entry(Element.V, 5.08),
            Map.entry(Element.FE, 2.56), Map.entry(Element.S, 0.53), Map.entry(Element.SI, 0.17), Map.entry(Element.AL, 0.231), Map.entry(Element.MG, 0.063),
            Map.entry(Element.K, 2.1), Map.entry(Element.NA, 0.53), Map.entry(Element.CA, 0.43), Map.entry(Element.P, 0.17), Map.entry(Element.F, 0.01),
            Map.entry(Element.PB, 0.17), Map.entry(Element.CU, 3.78), Map.entry(Element.ZN, 1.11), Map.entry(Element.NI, 4.49), Map.entry(Element.W, 18.3),
            Map.entry(Element.AG, 63.3), Map.entry(Element.BA, 1.1), Map.entry(Element.U, 0.0)));

    /** 一格石墨有多少 kmol 碳（1.6 t/m³）；打了孔道的一格剩多少；孔道装满时多少 kmol 铀。 */
    static final double SOLID_CARBON = 133;
    static final double CHANNEL_CARBON = 100;
    /** 一格重水慢化起来顶三格石墨（ξΣs 0.18 对 0.061 每厘米），吃掉的中子却只有零头：折成碳算，每个 0.00025 巴。 */
    static final double HEAVY_CARBON = 400;
    static final double HEAVY_ABSORPTION = 0.00025;
    static final double CHANNEL_URANIUM = 4.3;
    /**
     * 成分表最细只记到千分之一 mol，真实电极石墨里的硼是百万分之几。这里把记下来的硼按三百分之一算：
     * 电极石墨相当于 12 ppm，和三十年代的商品石墨一样（为玩而定的折算）。
     */
    static final double BORON_SCALE = 1.0 / 300;

    /** 一根燃料棒装多少 mol 铀；一格孔道几根。 */
    public static final double SLUG_MOL = 2.5;
    public static final int SLUGS_PER_CHANNEL = 4;

    /** 燃料里每个铀原子配着多少巴的杂质吸收。 */
    public static double fuelPoison(Mixture fuel) {
        double uranium = Uranium.uraniumMol(fuel);
        return uranium <= 0 ? 0 : absorption(fuel) / uranium;
    }

    private static double absorption(Mixture mixture) {
        double total = 0;
        for (var entry : mixture.asMap().entrySet()) {
            for (var atom : entry.getKey().formula().atoms().entrySet()) {
                total += entry.getValue() * atom.getValue() * ABSORPTION.getOrDefault(atom.getKey(), 1.0);
            }
        }
        return total;
    }

    /** 石墨每个碳原子因为含硼多吃几巴。 */
    public static double graphitePoison(Mixture graphite) {
        double carbon = 0, boron = 0;
        for (var entry : graphite.asMap().entrySet()) {
            carbon += entry.getValue() * entry.getKey().formula().atoms().getOrDefault(Element.C, 0);
            boron += entry.getValue() * entry.getKey().formula().atoms().getOrDefault(Element.B, 0);
        }
        return carbon <= 0 ? 0 : boron / carbon * BORON_SCALE * ABSORPTION.get(Element.B);
    }

    /**
     * 堆的结构。
     *
     * @param solid       实心石墨多少格（控制棒孔道也算）
     * @param heavy       重水箱多少格
     * @param channels    燃料孔道多少格
     * @param slugs       一共装了几根
     * @param metal       其中金属铀占几成
     * @param poison      石墨每个碳原子多吃的巴数，全堆平均
     * @param fuelPoison  燃料每个铀原子多吃的巴数，全堆平均
     * @param wornMegawattDays 每根平均烧了多少 MWd
     * @param dx,dy,dz    外形的长宽高
     */
    public record Lattice(int solid, int heavy, int channels, int slugs, double metal, double poison, double fuelPoison, double wornMegawattDays, int dx, int dy, int dz) {
        public int blocks() {
            return solid + heavy + channels;
        }

        private double graphiteCarbon() {
            return solid * SOLID_CARBON + channels * CHANNEL_CARBON;
        }

        /** 每个铀原子配几个碳原子。 */
        public double carbonPerUranium() {
            double uranium = CHANNEL_URANIUM * slugs / SLUGS_PER_CHANNEL;
            return uranium <= 0 ? Double.POSITIVE_INFINITY : (graphiteCarbon() + heavy * HEAVY_CARBON) / uranium;
        }

        public double resonanceEscape() {
            return slugs == 0 ? 1 : Math.exp(-(metal * METAL_RESONANCE + (1 - metal) * OXIDE_RESONANCE) / carbonPerUranium());
        }

        public double utilisation() {
            if (slugs == 0) return 0;
            double graphite = graphiteCarbon() / (graphiteCarbon() + heavy * HEAVY_CARBON);
            double each = graphite * (GRAPHITE_ABSORPTION + poison) + (1 - graphite) * HEAVY_ABSORPTION;
            return URANIUM_ABSORPTION / (URANIUM_ABSORPTION + fuelPoison + carbonPerUranium() * each * DISADVANTAGE);
        }

        /** 无限大时的增殖系数，扣掉燃耗。 */
        public double infinite() {
            return ETA_EPSILON * resonanceEscape() * utilisation() - WEAR * Math.min(2, wornMegawattDays / SLUG_LIFE);
        }

        /** 几何曲率，1/m²；缺角的、不规则的按体积比它的外框小多少加罚。 */
        public double buckling() {
            if (blocks() == 0) return 1e6;
            double box = (double) dx * dy * dz;
            return Math.PI * Math.PI * (1.0 / (dx * dx) + 1.0 / (dy * dy) + 1.0 / (dz * dz)) * Math.pow(box / blocks(), 2.0 / 3);
        }

        /** 冷的、没有毒、控制棒全提起时的 k。 */
        public double cold() {
            double wet = blocks() == 0 ? 0 : heavy / (double) blocks();
            return infinite() / (1 + (wet * HEAVY_MIGRATION_AREA + (1 - wet) * MIGRATION_AREA) * buckling());
        }

        /** 不行的话主要是哪一样：译文键后缀。 */
        public String weakness() {
            if (slugs == 0) return "no_fuel";
            if (cold() > 1) return "fine";
            if (fuelPoison > 0.3) return "dirty_fuel";
            if (poison > 0.002) return "dirty_graphite";
            if (infinite() > 1.02) return "too_small";
            return carbonPerUranium() < 90 ? "too_dense" : carbonPerUranium() > 190 ? "too_sparse" : "too_small";
        }
    }

    /** 燃料用到头：天然铀气冷堆每吨 4000 MWd。一根按它自己那 0.6 kg 算，合 2.4 MWd。 */
    public static final double SLUG_LIFE = SLUG_MOL * 0.23803 / 1000 * 4000;
    /** 用到头时 k 掉多少。 */
    static final double WEAR = 0.02;

    /** 控制棒插进去的每一格（一米）值多少：五根七米长的棒压得住七米见方的堆。 */
    static final double ROD_WORTH = 0.5;

    public static double rodWorth(double insertedBlocks, int pileBlocks) {
        return pileBlocks <= 0 ? 0 : ROD_WORTH * insertedBlocks / pileBlocks;
    }

    // ---- 动态：按真实的秒算。只有碘、氙跟着衰变走全模块的时间尺（一秒 24 分钟）。

    /** 缓发中子的份额、它们母核的衰变常数、中子一代的寿命（石墨堆约千分之一秒）。没有这千分之六点五，谁也控制不住。 */
    public static final double DELAYED = 0.0065;
    static final double PRECURSOR = 0.08;
    static final double GENERATION = 1e-3;
    /** 冷堆到热堆，每 K 掉这么多：天然铀石墨堆的燃料温度系数约 −2.5e-5。 */
    static final double TEMPERATURE = 2.5e-5;
    /** 满功率时每根燃料的功率，W，和那时氙吃掉的中子（按汉福德那样的通量，比同样功率密度的真堆高；为玩而定，不然看不到氙）。 */
    public static final double RATED_SLUG_WATTS = 16_000;
    static final double XENON_FULL = 0.026;
    static final double FLUX_RATIO = 3;
    private static final double IODINE_PER_SECOND = Math.log(2) / 6.57 * RadiationRules.HOURS_PER_SECOND;
    private static final double XENON_PER_SECOND = Math.log(2) / 9.14 * RadiationRules.HOURS_PER_SECOND;

    /** 中子源、天然自发裂变各相当于多少瓦的起步功率。 */
    public static final double SOURCE_WATTS = 0.01;
    public static final double SPONTANEOUS_WATTS = 1e-6;
    /** 计数管看得见的起点，W。 */
    public static final double VISIBLE_WATTS = 1e-3;

    /** 衰变热：四组指数，合起来是停堆那一刻的 6.5%，一分钟后约 4%，一小时后约 1%。按真实的秒算：照时间尺压缩，没等人看见就没了。 */
    private static final double[] HEAT_SHARE = {0.022, 0.020, 0.014, 0.009};
    private static final double[] HEAT_RATE = {1 / 15.0, 1 / 300.0, 1 / 4000.0, 1 / 60000.0};

    /** 燃料每根的热容，J/K（为玩而定：满功率时断了冷却，几秒就跳停堆，接着衰变热还会把它烧坏；落棒时还冷着，要十几分钟才过热，来得及接上风机）。 */
    static final double SLUG_HEAT = 400;
    /** 石墨外壳自己散掉的热，每格 W/K。 */
    static final double SHELL_LOSS = 0.04;
    /** 超过它包壳就开始烂，K：铀的相变和铝壳的熔点都在这上下。 */
    public static final double DAMAGE_K = 930;
    /** 自动停堆的定值，K。 */
    public static final double TRIP_K = 850;

    /** 一座堆此刻的样子。 */
    public static final class Core {
        /** 裂变功率、缓发中子母核（折成 W·s）。 */
        public double watts;
        double precursors;
        public double fuelK = 293;
        double iodine;
        public double xenon;
        final double[] decay = new double[HEAT_SHARE.length];
        /** 上一秒的 k 减一比 k，和倍增时间的倒数（1/s）。 */
        public double reactivity;
        public double rate;

        public double decayWatts() {
            double total = 0;
            for (double group : decay) total += group;
            return total;
        }

        /** 真正变成热的功率：裂变的九成三当场放出，其余由衰变慢慢放。 */
        public double heatWatts() {
            return watts * (1 - 0.065) + decayWatts();
        }

        /** 功率每 e 倍要多少秒；不涨返回正无穷。 */
        public double period() {
            return rate > 1e-5 ? 1 / rate : Double.POSITIVE_INFINITY;
        }

        public Core copy() {
            Core out = new Core();
            out.load(save());
            out.reactivity = reactivity;
            out.rate = rate;
            return out;
        }

        public double[] save() {
            double[] all = new double[6 + decay.length];
            all[0] = watts;
            all[1] = precursors;
            all[2] = fuelK;
            all[3] = iodine;
            all[4] = xenon;
            System.arraycopy(decay, 0, all, 6, decay.length);
            return all;
        }

        public void load(double[] all) {
            if (all.length < 6 + decay.length) return;
            watts = all[0];
            precursors = all[1];
            fuelK = Math.max(250, all[2]);
            iodine = all[3];
            xenon = all[4];
            System.arraycopy(all, 6, decay, 0, decay.length);
        }
    }

    /** 氙此刻吃掉的中子，和燃料热了以后少掉的，都按 k 算，和 {@link #rodWorth} 一个单位。 */
    public static double xenonWorth(double xenon) {
        return XENON_FULL * xenon;
    }

    public static double heatWorth(double fuelK) {
        return TEMPERATURE * (fuelK - 293);
    }

    // ---- 风机和它吹的锅炉

    /** 风机全速时每 K 温差带走多少瓦：燃料比锅水热两百度，就够一口水管锅炉、一台汽轮机。 */
    public static final double BLOWER_WATTS_PER_K = 4_500;

    /** 锅炉上一秒收得下几成：送去 joules 只收了 accepted，气就热着回来，下一秒带走的跟着少；收得完就慢慢恢复。 */
    public static double taken(double taken, double joules, double accepted) {
        return Math.clamp(accepted >= joules * 0.999 ? taken * 1.5 + 0.05 : taken * accepted / joules, 0.02, 1);
    }

    /**
     * 过一秒。
     *
     * @param inserted  插在堆里的控制棒一共几格
     * @param source    装着中子源
     * @param coolantWattsPerK 冷却气每 K 温差带走多少 W；coolantK 气回来时的温度
     * @param ambientK  堆周围的气温：屏蔽层往外漏的热走到那里
     * @return 冷却气带走的热，J
     */
    public static double step(Core core, Lattice lattice, double inserted, boolean source, double coolantWattsPerK, double coolantK,
            double ambientK) {
        double full = Math.max(1, lattice.slugs() * RATED_SLUG_WATTS);
        double flux = FLUX_RATIO * core.watts / full;
        core.xenon += (core.iodine - core.xenon) * (1 - Math.exp(-XENON_PER_SECOND)) - core.xenon * (1 - Math.exp(-flux * XENON_PER_SECOND));
        core.xenon = Math.max(0, core.xenon);
        core.iodine += (flux - core.iodine) * (1 - Math.exp(-IODINE_PER_SECOND));

        double k = lattice.cold() - rodWorth(inserted, lattice.blocks()) - xenonWorth(core.xenon) - heatWorth(core.fuelK);
        core.reactivity = k <= 0.01 ? -99 : (k - 1) / k;
        double before = core.watts;
        double feed = lattice.slugs() == 0 ? 0 : (source ? SOURCE_WATTS : SPONTANEOUS_WATTS) * DELAYED;
        int steps = 40;
        double dt = 1.0 / steps, taken = 0;
        double capacity = Math.max(1, lattice.slugs()) * SLUG_HEAT, shell = SHELL_LOSS * lattice.blocks();
        for (int i = 0; i < steps; i++) {
            double hot = Math.min(core.reactivity, DELAYED * 1.5);
            // implicit in the prompt neutrons, so that a thousandth of a second needs no thousand steps
            double growth = dt * (hot - DELAYED) / GENERATION;
            double next = (core.watts + dt * (PRECURSOR * core.precursors + feed) / GENERATION) / Math.max(0.05, 1 - growth);
            core.precursors = (core.precursors + dt * DELAYED * next) / (1 + dt * PRECURSOR);
            core.watts = next;
            for (int group = 0; group < core.decay.length; group++) {
                core.decay[group] += (HEAT_SHARE[group] * core.watts - core.decay[group]) * (1 - Math.exp(-HEAT_RATE[group] * dt));
            }
            double old = core.fuelK;
            double pull = coolantWattsPerK + shell;
            double steady = pull <= 0 ? Double.POSITIVE_INFINITY : (core.heatWatts() + coolantWattsPerK * coolantK + shell * ambientK) / pull;
            core.fuelK = pull <= 0 ? old + core.heatWatts() * dt / capacity : steady + (old - steady) * Math.exp(-pull * dt / capacity);
            taken += Math.max(0, coolantWattsPerK * ((old + core.fuelK) / 2 - coolantK)) * dt;
            core.reactivity -= TEMPERATURE * (core.fuelK - old);
        }
        core.rate = before <= 0 || core.watts <= 0 ? 0 : Math.log(core.watts / before);
        return taken;
    }

    /** 这一秒有几成燃料的包壳烂掉。 */
    public static double damage(double fuelK) {
        return fuelK <= DAMAGE_K ? 0 : Math.min(0.02, (fuelK - DAMAGE_K) / 20_000);
    }

    /** 烧到现在，一根每秒长多少燃耗，MWd。 */
    public static double burnPerSecond(double watts, int slugs) {
        return slugs <= 0 ? 0 : watts / slugs / 1e6 / RadiationRules.SECONDS_PER_DAY;
    }

    // ---- 重水

    /**
     * 天然水里每 6400 个氢有一个氘，电解时轻的先跑，剩在槽里的越来越重（1934 年维莫尔克的水电厂就这样做）。
     * 照实算，一升重水要电解上百吨水；这里按两万分之一算（为玩而定），仍是费电的大户。
     */
    public static final double WATER_PER_HEAVY = 6400 / 0.13 / 20_000;
    /** 电解 1 mB 水要多少焦：2 V，每 mol 水两 mol 电子，1 mB 是 1/18 mol。 */
    public static final double JOULES_PER_WATER_MB = 2.0 * 2 * 96485 / 18.015;

    // ---- 烧过的燃料

    /** 一根烧了 megawattDays、出堆 days 天的燃料，一米外 mSv/h。 */
    public static double spentStrength(double megawattDays, double days) {
        return megawattDays * SPENT_PER_MWD * (0.64 * Math.exp(-days / 5) + 0.30 * Math.exp(-days / 60) + 0.052 * Math.exp(-days / 400)
                + 0.008 * RadiationRules.remaining(days, RadiationRules.CAESIUM_137_DAYS));
    }

    /**
     * 刚出堆的燃料每 MWd 一米外 mSv/h。照实算是一万多，站在旁边一秒就没救了，来不及听见计数器响；
     * 按千分之一算（为玩而定），衰减的快慢照真的来。
     */
    static final double SPENT_PER_MWD = 12;
    /** 堆运行时每 MW 从没挡住的一面漏出来的，一米外 mSv/h（同样按千分之一）。 */
    public static final double RUNNING_PER_MW = 50;
    /** 泡够这么多天才能装进干罐：镁诺克斯燃料在水池里要泡一百天上下。 */
    public static final double POND_DAYS = 100;
    /** 一只干罐的钢和混凝土壁让多少漏出来。 */
    public static final double CASK_LEAK = 1e-3;

    private PileRules() {}
}
