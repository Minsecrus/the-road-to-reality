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
     *
     * @param salt   盐，一价离子的 mol：不是肥料也不是酸碱，是水晒干了留下的那些
     * @param host   根上的病认得哪一科的庄稼，没有是空串
     * @param blight 那病有多重，0～1
     * @param strain 地里站着的这一茬是什么品种（{@link Strain#code}）
     */
    public record Soil(double n, double p, double k, double ph, double leach, boolean burned, long day,
            double salt, String host, double blight, String strain) {
        public Soil {
            n = Math.max(0, n);
            p = Math.max(0, p);
            k = Math.max(0, k);
            salt = Math.max(0, salt);
            ph = clamp(ph, MIN_PH, MAX_PH);
            blight = clamp(blight, 0, 1);
        }

        public Soil(Nutrients store, double ph, double leach, boolean burned, long day) {
            this(store.n(), store.p(), store.k(), ph, leach, burned, day, 0, "", 0, "");
        }

        /** 装到这么满的一块地，百分数。 */
        public static Soil filled(double n, double p, double k, double ph) {
            return new Soil(new Nutrients(n / 100 * HOLDS.n(), p / 100 * HOLDS.p(), k / 100 * HOLDS.k()), ph, 1, false, UNSETTLED);
        }

        public Nutrients store() {
            return new Nutrients(n, p, k);
        }

        public Soil with(Nutrients store) {
            return new Soil(store.n(), store.p(), store.k(), ph, leach, burned, day, salt, host, blight, strain);
        }

        public Soil withPh(double ph) {
            return new Soil(n, p, k, ph, leach, burned, day, salt, host, blight, strain);
        }

        public Soil onDay(long day) {
            return new Soil(n, p, k, ph, leach, burned, day, salt, host, blight, strain);
        }

        public Soil withSalt(double salt) {
            return new Soil(n, p, k, ph, leach, burned, day, salt, host, blight, strain);
        }

        public Soil onceBurned() {
            return new Soil(n, p, k, ph, leach, true, day, salt, host, blight, strain);
        }

        public Soil sickFor(String host, double blight) {
            return new Soil(n, p, k, ph, leach, burned, day, salt, host, blight, strain);
        }

        public Soil sownWith(Strain strain) {
            return new Soil(n, p, k, ph, leach, burned, day, salt, host, blight, strain.code());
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

        /** 土壤溶液的电导率，dS/m：量盐分通用的说法。 */
        public double conductivity() {
            return salt / SALT_PER_DS;
        }
    }

    /**
     * 作物要多肥的地：氮磷钾各要存到几成才长得足（{@link #HOLDS} 的比例）。带走多少不在这里，由收下来的东西自己有多少定
     * （{@link PlantMatter}）。fixes：豆科，氮从空气里来。
     *
     * @param saltFrom 电导率过了这个数开始减产，dS/m
     * @param saltLoss 每超出 1 dS/m 减产百分之几
     * @param family   哪一科，连作积的病按科算；空串是不怕连作的
     * @param growsK   低于这个气温就不长
     */
    public record Needs(double needN, double needP, double needK, boolean fixes, double phMin, double phMax,
            double saltFrom, double saltLoss, String family, double growsK) {
        public Needs salt(double from, double lossPercent) {
            return new Needs(needN, needP, needK, fixes, phMin, phMax, from, lossPercent, family, growsK);
        }

        public Needs kin(String family, double growsK) {
            return new Needs(needN, needP, needK, fixes, phMin, phMax, saltFrom, saltLoss, family, growsK);
        }

        /** 换成这个品种：耐盐、耐寒的各让一步。 */
        public Needs of(Strain strain) {
            return strain.common() ? this : new Needs(needN, needP, needK, fixes, phMin, phMax, saltFrom + Strain.SALT_PER_STEP * strain.salt(), saltLoss,
                    family, growsK - Strain.COLD_K_PER_STEP * strain.cold());
        }
    }

    /** 需求档。NEGATIVE 是豆科的氮。 */
    public enum Level {
        NEGATIVE(0), LOW(0.25), MEDIUM(0.5), HIGH(0.7);

        public final double need;

        Level(double need) {
            this.need = need;
        }
    }

    public static Needs needs(Level n, Level p, Level k, double phMin, double phMax) {
        // Nothing said about salt and warmth: middling, as most vegetables are, and no kin to anything.
        return new Needs(n.need, p.need, k.need, n == Level.NEGATIVE, phMin, phMax, 1.7, 10, "", 278);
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

    // ---- 盐

    /**
     * 土壤溶液的电导率每高 1 dS/m，一格地的耕层里多这么多盐。250 kg 土泡透含水四成，合 100 L；1 dS/m 是每升 0.64 g
     * 盐（粮农组织 29 号报告的换算），按氯化钠算 1.1 mol。
     */
    public static final double SALT_PER_DS = 1.1;
    /** 电导率过了它，地面就泛白：美国盐土实验室定盐渍土的那条线，4 dS/m。 */
    public static final double SALINE_DS = 4;
    /** 平原平均的天气，一格地一天晒掉多少水，L（4 mm，参考作物蒸散量的中等数）。 */
    private static final double EVAPORATES_L = 4;
    /** 晒掉的水大头由太阳的热定，空气干湿只管这么多（Penman 公式里的两项；两成是估计，这样利雅得比俄克拉何马城多七成）。 */
    private static final double BY_DRYNESS = 0.2;
    /** 大水漫灌，浇下去的有六成叫太阳和庄稼用掉，四成往下漏（地面灌溉的田间效率）。 */
    public static final double IRRIGATION_EFFICIENCY = 0.6;
    /** 一整天雨落下多少，L：俄克拉何马城一年 900 mm，分在一年六分之一的雨天里。 */
    public static final double RAIN_L = 16;
    /** 漏下去这么多水，耕层里的盐剩下 1/e：经验上，水深是土深的一半就带走八成。耕层 0.2 m。 */
    public static final double FLUSH_L = 62;
    /** 浇了水又没有沟排，地下水位就上来，蒸掉的水有三成是从底下吸上来的，带着底下的盐。 */
    public static final double RISES = 0.3;
    /** 干旱盆地的浅层地下水，每升 6 g 盐，是估计：真实的从三克到十几克都有。雨多的地方早淋干净了。 */
    public static final double ARID_GROUNDWATER = 0.1;

    /**
     * 这块地的水怎么走。
     *
     * @param rain       那一天淋在地上的雨占了一天的几成
     * @param dries      这里平均的天气晒得多快，平原是 1
     * @param irrigated  浇着水
     * @param perLitre   浇的水每升带来什么：盐、肥、酸碱都在里面
     * @param arrives    要浇的水实际来了几成
     * @param drained    四格之内有更低的沟或者暗管，漏下去的水走得掉
     * @param groundSalt 底下的水每升多少盐，mol
     */
    public record Water(LongFunction<Double> rain, double dries, boolean irrigated, Dose perLitre, double arrives, boolean drained, double groundSalt) {
        private static final Dose NOTHING = new Dose(Nutrients.NONE, 0, 0, 0);

        /** 只有雨水的地。 */
        public static Water rainOnly(LongFunction<Double> rain) {
            return new Water(rain, 1, false, NOTHING, 0, false, 0);
        }

        /** 不下雨的一天晒掉多少，L。 */
        double evaporatesL() {
            return EVAPORATES_L * (1 + BY_DRYNESS * (dries - 1));
        }

        /** 不下雨的一天要浇多少，L。 */
        public double demandL() {
            return irrigated ? evaporatesL() / IRRIGATION_EFFICIENCY : 0;
        }
    }

    /** 从 from 到 to（不含）这些天一共要浇多少，L。 */
    public static double demandL(Water water, long from, long to) {
        double sum = 0;
        for (long day = from; day < to; day++) sum += water.demandL() * (1 - water.rain().apply(day));
        return sum;
    }

    /**
     * 结算的结果。washed 是冲走的总量；reached 是其中今天还在河里的，早些天冲走的已经下海。
     * saltOut 是带走的盐，drainedL 是漏下去、从沟里走掉的水。
     */
    public record Settled(Soil soil, Nutrients washed, Nutrients reached, double saltOut, double drainedL) {}

    /**
     * 把 soil 从上次结算的那天算到 today（不含）。一天一步，所以天天结算和隔一个月一起结算完全一样。
     *
     * @param natural 这里天然的地力
     */
    public static Settled settle(Soil soil, Nutrients natural, long today, Water water) {
        if (soil.day() == UNSETTLED || today < soil.day()) return new Settled(soil.onDay(today), Nutrients.NONE, Nutrients.NONE, 0, 0);
        Nutrients store = soil.store();
        Nutrients washed = Nutrients.NONE;
        Nutrients reached = Nutrients.NONE;
        double ph = soil.ph(), salt = soil.salt(), saltOut = 0, drainedL = 0, blight = soil.blight();
        for (long day = soil.day(); day < today; day++) {
            double falling = water.rain().apply(day);
            double poured = water.demandL() * (1 - falling) * water.arrives();
            store = store.plus(water.perLitre().nutrients().times(poured));
            ph = clamp(ph + water.perLitre().base() * poured / PH_BUFFER_MOL, MIN_PH, MAX_PH);
            salt += water.perLitre().salt() * poured;
            store = new Nutrients(release(store.n(), natural.n()), release(store.p(), natural.p()), release(store.k(), natural.k()));
            double seeping = soil.leach() * (water.irrigated() ? Math.max(falling, AVERAGE_RAIN) : falling);
            double flushed = Math.min(1, falling / WASHED_OFF_IN);
            Nutrients gone = new Nutrients(lost(store.n(), HOLDS.n(), flushed, seeping * LEACHED_PER_WET_DAY.n()),
                    lost(store.p(), HOLDS.p(), flushed, 0), lost(store.k(), HOLDS.k(), flushed, seeping * LEACHED_PER_WET_DAY.k()));
            store = store.minus(gone);
            washed = washed.plus(gone);
            reached = reached.plus(gone.times(PollutionRules.decay(1, PollutionRules.NUTRIENT_HALF_LIFE_DAYS, today - 1 - day)));
            // Rain beyond what the sun takes back goes down; irrigation goes down only where it can get away.
            double through = Math.max(0, falling * (RAIN_L - water.evaporatesL()));
            if (water.drained()) {
                double spare = poured * (1 - IRRIGATION_EFFICIENCY);
                through += spare;
                drainedL += spare;
            } else if (water.irrigated()) {
                salt += water.groundSalt() * RISES * water.evaporatesL() * (1 - falling);
            }
            double carried = salt * (1 - Math.exp(-through / FLUSH_L));
            salt -= carried;
            saltOut += carried;
            blight *= FADES_PER_DAY;
        }
        return new Settled(soil.with(store).withPh(ph).withSalt(salt).sickFor(soil.host(), blight).onDay(today), washed, reached, saltOut, drainedL);
    }

    private static double release(double store, double natural) {
        return store >= natural ? store : Math.min(natural, store + DAILY_RELEASE * natural);
    }

    // ---- 连作

    /** 同一科接着收一茬，根上的病往最重走三成；换一科收一茬，只剩三成。 */
    private static final double BUILDS = 0.3, BREAKS = 0.3;
    /** 没有寄主，病菌自己也死，一季剩一半。 */
    private static final double FADES_PER_DAY = Math.pow(0.5, 1.0 / SEASON_DAYS);
    /**
     * 病到最重，减产这么多。英国萨克斯曼德姆的长期试验，全蚀病重的年份，连作小麦施足了氮也比豆茬、草茬之后的少收
     * 0.8 吨，约合一成；没有防治的田更糟。取三成半，为的是四五茬就看得出来。
     */
    public static final double BLIGHT_LOSS = 0.35;

    /** 收了一茬 family 科的庄稼以后，地里的病。不怕连作的（空串）当作换茬。 */
    private static Soil blight(Soil soil, String family) {
        if (!family.isEmpty() && family.equals(soil.host())) return soil.sickFor(family, soil.blight() + BUILDS * (1 - soil.blight()));
        double left = soil.blight() * BREAKS;
        // Two hosts cannot both be remembered: the new one takes the ground once the old disease is down.
        return family.isEmpty() || left > BUILDS / 2 ? soil.sickFor(soil.host(), left) : soil.sickFor(family, BUILDS / 2);
    }

    /** 连作病给这一科的庄稼留下几成。 */
    public static double healthFactor(Soil soil, Needs crop) {
        return crop.family().isEmpty() || !crop.family().equals(soil.host()) ? 1 : 1 - BLIGHT_LOSS * soil.blight();
    }

    /** 盐给庄稼留下几成：过了起点以后按电导率直线往下（Maas、Hoffman 1977）。 */
    public static double saltFactor(Soil soil, Needs crop) {
        return Math.max(0, 1 - Math.max(0, soil.conductivity() - crop.saltFrom()) * crop.saltLoss() / 100);
    }

    // ---- 冷热

    /** 喜凉的庄稼过了这个温度也长不动：小麦、豌豆、马铃薯在日平均 24 ℃ 以上就早衰、不结实。 */
    private static final double COOL_TOO_HOT_K = 297, COOL_STOPS_K = 308;

    /** 日平均气温 dailyK 下长得多快，平原是 1（{@link AirTemperature#growing}）。 */
    public static double warmthFactor(double dailyK, Needs crop) {
        double pace = AirTemperature.growing(dailyK, crop.growsK());
        boolean cool = crop.growsK() < 280;
        return cool && dailyK > COOL_TOO_HOT_K ? pace * Math.max(0, (COOL_STOPS_K - dailyK) / (COOL_STOPS_K - COOL_TOO_HOT_K)) : pace;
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

    /** 产量系数 = min(N, P, K 各自的满足度) × pH、盐、连作病各留下的几成。 */
    public static double yieldFactor(Soil soil, Needs crop) {
        double least = Math.min(satisfaction(soil.fullN(), crop.needN()),
                Math.min(satisfaction(soil.fullP(), crop.needP()), satisfaction(soil.fullK(), crop.needK())));
        return least * phFactor(soil.ph(), crop.phMin(), crop.phMax()) * saltFactor(soil, crop) * healthFactor(soil, crop);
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
        return blight(soil.with(soil.store().minus(change).positive()), crop.family());
    }

    // ---- 施肥

    /** 让一格田的 pH 动 1 要多少 mol 酸或碱：耕层 250 kg，壤土的缓冲量约 30 mmol/(kg·pH)。 */
    public static final double PH_BUFFER_MOL = 7.5;
    public static final double GYPSUM_NEUTRAL_PH = 7.5;
    /** 轻壤土的犁耕比阻，Pa：犁切开的断面每平方米要这么大的劲。黏土高一两倍。 */
    public static final double PLOUGHING_PASCALS = 25_000;
    /** 木犁只划开表土五厘米，耕一格（一平方米）要做的功，J。 */
    public static final double ARD_JOULES = 0.05 * PLOUGHING_PASCALS;
    /** 刀耕火种：烧掉的草木还给土的磷和钾，和一份草木灰的碱。一块地只生效一次。 */
    public static final Dose BURNT_BRUSH = new Dose(new Nutrients(0, 0.026, 0.48), 3.75, 0, 0);

    /**
     * 施下去的一份。base：中和得掉多少 mol 酸，负的是酸；gypsum：石膏的 mol，只对偏碱的地有用；
     * salt：留在土里的盐，一价离子的 mol。
     */
    public record Dose(Nutrients nutrients, double base, double gypsum, double salt) {
        public boolean isEmpty() {
            return nutrients.isEmpty() && base == 0 && gypsum <= 0 && salt <= 0;
        }

        public Dose times(double factor) {
            return new Dose(nutrients.times(factor), base * factor, gypsum * factor, salt * factor);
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

    /** 每 mol 溶在水里留下多少盐，按一价离子算。硝酸盐、碳酸盐里的离子叫根吃掉或者中和掉了，不算。 */
    private static final Map<String, Double> SALT = Map.of("sodium_chloride", 1.0, "sylvite", 1.0, "ammonium_chloride", 1.0, "sodium_sulfate", 2.0,
            "calcium_chloride", 2.0, "magnesium_chloride", 2.0, "magnesium_sulfate", 2.0, "sodium_carbonate", 2.0, "sodium_hydroxide", 1.0);

    /** 一份有化学成分的肥料，照成分折；浇地的水里溶着的东西也是它。 */
    public static Dose dose(Mixture mixture) {
        double base = 0, gypsum = 0, salt = 0;
        for (var part : mixture.asMap().entrySet()) {
            String id = part.getKey().id();
            base += BASE.getOrDefault(id, 0.0) * part.getValue();
            salt += SALT.getOrDefault(id, 0.0) * part.getValue();
            if (id.equals("gypsum")) gypsum += part.getValue();
        }
        return new Dose(Nutrients.of(mixture), base, gypsum, salt);
    }

    /** 施下去：养分全数加进去，存不下的浮在面上等雨；石膏只把偏碱的地往中性拉（钙换下黏土上的钠）。 */
    public static Soil apply(Soil soil, Dose dose) {
        double ph = soil.ph() + dose.base() / PH_BUFFER_MOL;
        if (dose.gypsum() > 0 && ph > GYPSUM_NEUTRAL_PH) ph = Math.max(GYPSUM_NEUTRAL_PH, ph - 2 * dose.gypsum() / PH_BUFFER_MOL);
        return soil.with(soil.store().plus(dose.nutrients())).withPh(ph).withSalt(soil.salt() + dose.salt());
    }

    /** 把产量系数落到整数个掉落物上；小数部分按 roll（0～1）决定进位。 */
    public static int scaledCount(int count, double factor, double roll) {
        double exact = count * Math.max(0, factor);
        int whole = (int) Math.floor(exact);
        return whole + (roll < exact - whole ? 1 : 0);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private SoilRules() {}
}
