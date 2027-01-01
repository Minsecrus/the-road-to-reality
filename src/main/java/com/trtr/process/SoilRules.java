package com.trtr.process;

import java.util.Map;
import java.util.function.LongFunction;

import com.trtr.chem.Mixture;

/**
 * 土壤肥力（docs/020 第三节）。纯规则：一格田里的氮磷钾按 mol 记，收走多少扣多少，施进多少加多少，
 * 地自己一天天往天然的肥力回，雨水往河里带。
 */
public final class SoilRules {
    /**
     * 一格田（1 m²，耕层约 250 kg 土）存得住、作物也用得上的养分，mol。取肥沃农田实测的上限：
     * 可矿化氮 190 mg/kg，有效磷 32 mg/kg，交换性钾 250 mg/kg。再多就浮在土面上，下雨冲走。
     */
    public static final Nutrients HOLDS = new Nutrients(3.3, 0.26, 1.6);
    public static final double MIN_PH = 4;
    public static final double MAX_PH = 9;
    /** pH 偏离适宜范围这么多时产量归零，其间线性。 */
    public static final double PH_TOLERANCE = 1.5;
    /** 一季的长度（游戏日）。庄稼一两天就熟，所以地力的快慢都拿一季当现实里的一年。 */
    public static final int SEASON_DAYS = 4;
    /** 没有记录结算到哪一天：旧存档里从没收过的地。 */
    public static final long UNSETTLED = -1;

    /**
     * 一块耕地，n、p、k 是 mol。leach 是流失的倍数（丛林表层 4：雨大，红壤又存不住）；burned 记录刀耕火种已用过；
     * day 是结算到了哪一天，当天的还没算。
     */
    public record Soil(double n, double p, double k, double ph, double leach, boolean burned, long day) {
        public Soil {
            n = Math.max(0, n);
            p = Math.max(0, p);
            k = Math.max(0, k);
            ph = clamp(ph, MIN_PH, MAX_PH);
        }

        public Soil(Nutrients store, double ph, double leach, boolean burned, long day) {
            this(store.n(), store.p(), store.k(), ph, leach, burned, day);
        }

        /** 装到这么满的一块地，百分数。 */
        public static Soil filled(double n, double p, double k, double ph) {
            return new Soil(n / 100 * HOLDS.n(), p / 100 * HOLDS.p(), k / 100 * HOLDS.k(), ph, 1, false, UNSETTLED);
        }

        public Nutrients store() {
            return new Nutrients(n, p, k);
        }

        public Soil with(Nutrients store) {
            return new Soil(store, ph, leach, burned, day);
        }

        public Soil withPh(double ph) {
            return new Soil(n, p, k, ph, leach, burned, day);
        }

        public Soil onDay(long day) {
            return new Soil(n, p, k, ph, leach, burned, day);
        }

        /** 各占存得下的几成，0～1；浮在面上的不算。 */
        public double fullN() {
            return Math.min(1, n / HOLDS.n());
        }

        public double fullP() {
            return Math.min(1, p / HOLDS.p());
        }

        public double fullK() {
            return Math.min(1, k / HOLDS.k());
        }
    }

    /**
     * 作物要多肥的地：氮磷钾各要存到几成才长得足（{@link #HOLDS} 的比例）。带走多少不在这里，由收下来的东西自己有多少定
     * （{@link PlantMatter}）。fixes：豆科，氮从空气里来。
     */
    public record Needs(double needN, double needP, double needK, boolean fixes, double phMin, double phMax) {}

    /** 需求档。NEGATIVE 是豆科的氮。 */
    public enum Level {
        NEGATIVE(0), LOW(0.25), MEDIUM(0.5), HIGH(0.7);

        public final double need;

        Level(double need) {
            this.need = need;
        }
    }

    public static Needs needs(Level n, Level p, Level k, double phMin, double phMax) {
        return new Needs(n.need, p.need, k.need, n == Level.NEGATIVE, phMin, phMax);
    }

    /** 群系类别的天然肥力。 */
    public enum BiomeClass {
        /** 草原、河漫滩：高。 */
        FERTILE(80, 80, 80, 6.8, 1),
        /** 丛林：表层高，但一季就耗尽。 */
        JUNGLE(60, 60, 60, 6.0, 4),
        /** 沙地、针叶林：酸而贫。 */
        POOR(35, 30, 35, 5.2, 1),
        /** 其余。 */
        ORDINARY(60, 55, 60, 6.5, 1);

        private final Soil soil;

        BiomeClass(double n, double p, double k, double ph, double leach) {
            soil = new Soil(Soil.filled(n, p, k, ph).store(), ph, leach, false, UNSETTLED);
        }

        /** 没开垦过的地。 */
        public Soil initial() {
            return soil;
        }
    }

    // ---- 一天天过去

    /**
     * 地力低于天然水平时，一天补回天然水平的这么多：氮由固氮菌从空气里固，磷、钾从矿物里慢慢放出来。
     * 一季补一成，氮合每公顷每年 25～40 公斤，正是洛桑试验站百年不施肥的麦田靠自然得到的那一份。
     */
    public static final double DAILY_RELEASE = 0.1 / SEASON_DAYS;
    /** 下一整天雨，存着的氮走一成半，钾走百分之三；一年里有雨的时候约占六分之一。磷粘在土粒上，不随水走。 */
    private static final Nutrients LEACHED_PER_WET_DAY = new Nutrients(0.15, 0, 0.03);
    /** 浮在土面上的，下上这么长一阵雨（占一天的比例）就冲光了。 */
    private static final double WASHED_OFF_IN = 0.1;
    /** 原版的天气平均有这么多时候在下雨：雨期 12000～24000 刻，晴期 12000～180000 刻。没有记录的日子和水渠浇着的地按它算。 */
    public static final double AVERAGE_RAIN = 18000.0 / (18000 + 96000);

    /** 结算的结果。washed 是冲走的总量；reached 是其中今天还在河里的，早些天冲走的已经下海。 */
    public record Settled(Soil soil, Nutrients washed, Nutrients reached) {}

    /**
     * 把 soil 从上次结算的那天算到 today（不含）。一天一步，所以天天结算和隔一个月一起结算完全一样。
     *
     * @param natural   这里天然的地力
     * @param rain      那一天淋在地上的雨占了一天的几成
     * @param watered   渠水常年浇着：不下雨也往下渗
     */
    public static Settled settle(Soil soil, Nutrients natural, long today, LongFunction<Double> rain, boolean watered) {
        if (soil.day() == UNSETTLED || today < soil.day()) return new Settled(soil.onDay(today), Nutrients.NONE, Nutrients.NONE);
        Nutrients store = soil.store();
        Nutrients washed = Nutrients.NONE;
        Nutrients reached = Nutrients.NONE;
        for (long day = soil.day(); day < today; day++) {
            store = new Nutrients(release(store.n(), natural.n()), release(store.p(), natural.p()), release(store.k(), natural.k()));
            double falling = rain.apply(day);
            double seeping = soil.leach() * (watered ? Math.max(falling, AVERAGE_RAIN) : falling);
            double flushed = Math.min(1, falling / WASHED_OFF_IN);
            Nutrients gone = new Nutrients(lost(store.n(), HOLDS.n(), flushed, seeping * LEACHED_PER_WET_DAY.n()),
                    lost(store.p(), HOLDS.p(), flushed, 0), lost(store.k(), HOLDS.k(), flushed, seeping * LEACHED_PER_WET_DAY.k()));
            store = store.minus(gone);
            washed = washed.plus(gone);
            reached = reached.plus(gone.times(PollutionRules.decay(1, PollutionRules.NUTRIENT_HALF_LIFE_DAYS, today - 1 - day)));
        }
        return new Settled(soil.with(store).onDay(today), washed, reached);
    }

    private static double release(double store, double natural) {
        return store >= natural ? store : Math.min(natural, store + DAILY_RELEASE * natural);
    }

    private static double lost(double store, double holds, double flushed, double leached) {
        double over = Math.max(0, store - holds);
        return over * flushed + (store - over) * (1 - Math.exp(-leached));
    }

    // ---- 种和收

    public static double satisfaction(double full, double need) {
        return need <= 0 ? 1 : Math.min(1, full / need);
    }

    public static double phFactor(double ph, double min, double max) {
        double off = ph < min ? min - ph : ph > max ? ph - max : 0;
        return Math.max(0, 1 - off / PH_TOLERANCE);
    }

    /** 产量系数 = min(N, P, K 各自的满足度) × pH 系数。 */
    public static double yieldFactor(Soil soil, Needs crop) {
        double least = Math.min(satisfaction(soil.fullN(), crop.needN()),
                Math.min(satisfaction(soil.fullP(), crop.needP()), satisfaction(soil.fullK(), crop.needK())));
        return least * phFactor(soil.ph(), crop.phMin(), crop.phMax());
    }

    /** 一茬长足的豆子，根和残茬留在地里的氮，mol（蚕豆、大豆之后的地每公顷多 50～70 公斤）。 */
    public static final double LEGUME_LEAVES_N = 0.4;

    /** 这块地的存货供得起带走 taken 的几成：豆科的氮不用地里出。 */
    public static double affords(Soil soil, Needs crop, Nutrients taken) {
        return soil.store().covers(crop.fixes() ? new Nutrients(0, taken.p(), taken.k()) : taken);
    }

    /** 收获一次：扣去收下来的东西里有的；豆科的氮来自空气，还留一份在地里。factor 是这一茬长到了几成。 */
    public static Soil harvest(Soil soil, Needs crop, Nutrients taken, double factor) {
        Nutrients change = crop.fixes() ? new Nutrients(-LEGUME_LEAVES_N * factor, taken.p(), taken.k()) : taken;
        return soil.with(soil.store().minus(change).positive());
    }

    // ---- 施肥

    /** 让一格田的 pH 动 1 要多少 mol 酸或碱：耕层 250 kg，壤土的缓冲量约 30 mmol/(kg·pH)。 */
    public static final double PH_BUFFER_MOL = 7.5;
    public static final double GYPSUM_NEUTRAL_PH = 7.5;
    /** 刀耕火种：烧掉的草木还给土的磷和钾，和一份草木灰的碱。一块地只生效一次。 */
    public static final Dose BURNT_BRUSH = new Dose(new Nutrients(0, 0.026, 0.48), 3.75, 0);

    /**
     * 施下去的一份。base：中和得掉多少 mol 酸，负的是酸；gypsum：石膏的 mol，只对偏碱的地有用。
     */
    public record Dose(Nutrients nutrients, double base, double gypsum) {
        public boolean isEmpty() {
            return nutrients.isEmpty() && base == 0 && gypsum <= 0;
        }

        public Dose times(double factor) {
            return new Dose(nutrients.times(factor), base * factor, gypsum * factor);
        }

        /** 在一格偏碱的地（石膏）或中性的地上让 pH 动多少。 */
        public double phShift() {
            return (base - 2 * gypsum) / PH_BUFFER_MOL;
        }
    }

    /**
     * 每 mol 肥料在土里相当于多少碱。碳酸盐、氢氧化物、氧化物按中和量；铵被硝化放出酸，硝态氮被根吸走时放出碱，
     * 按皮埃尔（Pierre 1933）的当量：铵态氮 −1.5、硝态氮 +0.5，所以硫酸铵每公斤氮要 5.4 kg 碳酸钙来配，硝酸铵只要 1.8 kg。
     * 磷酸三钙溶开要吃掉四份酸，骨粉和磷渣因此略带碱性。
     */
    private static final Map<String, Double> BASE = Map.ofEntries(
            Map.entry("calcium_carbonate", 2.0), Map.entry("calcium_hydroxide", 2.0), Map.entry("calcium_oxide", 2.0),
            Map.entry("magnesium_carbonate", 2.0), Map.entry("magnesium_hydroxide", 2.0),
            Map.entry("magnesium_oxide", 2.0), Map.entry("dolomite", 4.0), Map.entry("potassium_carbonate", 2.0),
            Map.entry("potassium_nitrate", 0.5), Map.entry("calcium_nitrate", 1.0), Map.entry("tricalcium_phosphate", 4.0),
            Map.entry("ammonium_nitrate", -1.0), Map.entry("ammonium_sulfate", -3.0), Map.entry("ammonium_chloride", -1.5));

    /** 一份有化学成分的肥料，照成分折。 */
    public static Dose dose(Mixture mixture) {
        double base = 0, gypsum = 0;
        for (var part : mixture.asMap().entrySet()) {
            String id = part.getKey().id();
            base += BASE.getOrDefault(id, 0.0) * part.getValue();
            if (id.equals("gypsum")) gypsum += part.getValue();
        }
        return new Dose(Nutrients.of(mixture), base, gypsum);
    }

    /** 施下去：养分全数加进去，存不下的浮在面上等雨；石膏只把偏碱的地往中性拉（钙换下黏土上的钠）。 */
    public static Soil apply(Soil soil, Dose dose) {
        double ph = soil.ph() + dose.base() / PH_BUFFER_MOL;
        if (dose.gypsum() > 0 && ph > GYPSUM_NEUTRAL_PH) ph = Math.max(GYPSUM_NEUTRAL_PH, ph - 2 * dose.gypsum() / PH_BUFFER_MOL);
        return soil.with(soil.store().plus(dose.nutrients())).withPh(ph);
    }

    /** 把产量系数落到整数个掉落物上；小数部分按 roll（0～1）决定进位。 */
    public static int scaledCount(int count, double factor, double roll) {
        double exact = count * Math.max(0, Math.min(1, factor));
        int whole = (int) Math.floor(exact);
        return whole + (roll < exact - whole ? 1 : 0);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private SoilRules() {}
}
