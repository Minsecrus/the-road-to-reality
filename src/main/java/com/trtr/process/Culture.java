package com.trtr.process;

/**
 * 发酵（docs/020 发酵）：缸里同时长着要的菌和不要的菌，谁先占满谁说了算。纯规则，数以每毫升的菌数（取对数）记。
 *
 * <p>同一条规律管酒、醋、奶酪：要的菌（酵母、乳酸菌）和杂菌各按温度长（Rosso 的基数温度模型：最低、最适、最高三个温度），
 * 一起分一缸养料，满了谁也长不动。起头时谁多，看接种：留着上一缸的酵母、上一缸的乳清（老汤），要的菌一开头就多五个数量级；
 * 缸没烫过、奶放久了，杂菌一开头就多。煮开的麦汁里什么都没有了。盐、酒精、酸压杂菌比压要的菌狠，所以盐腌、
 * 发足了的酒放得住。凉一点要的菌占便宜：酵母在五度还长，大肠菌一类十度以下几乎不动，这是酒窖和奶酪窖的来历。
 *
 * <p>杂菌占了上风，这一缸就坏了（酒变醋、奶酪烂）；没占上风、却也长到了十万以上，东西看着好好的，吃了照样闹肚子，
 * 只有贴了签的那一批查得回去。
 */
public final class Culture {
    /** 一毫升里满了是多少（对数）：三亿上下，糖和奶就只够这么多。 */
    public static final double FULL = 8.5;
    /** 杂菌长到这么多（对数），吃了要闹肚子：致病菌的感染量在十万上下。 */
    public static final double SICKENS = 5;

    /** 一种菌：三个基数温度（K）和最适温度下每小时长几倍的自然对数。 */
    public record Germ(double minK, double optK, double maxK, double perHour) {
        /** 这个温度下每小时的比生长率（Rosso 1995 的 CTMI）。 */
        public double rate(double airK) {
            if (airK <= minK || airK >= maxK) return 0;
            double t = airK, lo = minK, hi = maxK, opt = optK;
            double num = (t - hi) * (t - lo) * (t - lo);
            double den = (opt - lo) * ((opt - lo) * (t - opt) - (opt - hi) * (opt + lo - 2 * t));
            return Math.max(0, perHour * num / den);
        }
    }

    /** 酿酒酵母：五度还长，最适三十度。 */
    public static final Germ YEAST = new Germ(275, 305, 318, 0.35);
    /** 乳酸菌（乳酸乳球菌）：奶酪和腌菜里要的。 */
    public static final Germ LACTIC = new Germ(277, 303, 313, 0.7);
    /** 杂菌和致病菌（大肠菌、沙门菌一类）：十度以下几乎不长，最适是人的体温，长得最快。 */
    public static final Germ SPOILAGE = new Germ(280, 310, 320, 1.2);

    /**
     * 一缸。good、bad 是两边的菌数（对数），done 是做成了几成（酒里的糖吃掉几成、奶酪熟了几成）。
     */
    public record Batch(double good, double bad, double done) {
        public boolean spoiled() {
            return bad > good;
        }

        /** 吃了会不会闹肚子，0 没事，1～3 越来越重。 */
        public int sickness() {
            return bad < SICKENS ? 0 : bad < SICKENS + 1.5 ? 1 : bad < SICKENS + 3 ? 2 : 3;
        }

        public boolean finished() {
            return done >= 1;
        }
    }

    /**
     * 缸里做的是什么：要的菌，压杂菌的（盐、做成以后的酒或酸，杂菌的长速乘几），做成要几天（最适温度下满缸的菌）。
     *
     * @param hours      最适温度、满缸的时候做成要的小时数：酒四天，奶酪半天（二十度上下各要一倍多）
     * @param salted     开头就压杂菌的（盐）
     * @param madeStops  做成以后的东西（酒精、乳酸）把杂菌压到几成
     */
    public record Kind(Germ good, double hours, double salted, double madeStops) {}

    /** 一缸麦芽汁发成酒：四天上下（二十度，艾尔酵母）。酒精上来以后杂菌只剩一成的长速。 */
    public static final Kind ALE = new Kind(YEAST, 96, 1, 0.1);
    /** 奶加盐、加老汤做奶酪：凝乳、出乳清、压榨，二十度上下一天一夜；盐把杂菌压到一半，酸上来以后再压到两成。 */
    public static final Kind CHEESE = new Kind(LACTIC, 12, 0.5, 0.2);
    /**
     * 腌菜：盐、乳酸菌、隔绝空气，三样缺一不可。最适温度下三天发透，十八度上的一缸酸菜要两三个星期，
     * 和现实一样。盐水二到五个百分点，把杂菌压到三成；酸上来以后再压到一成半，所以腌菜放得住。
     * 压住了不透气，霉和产膜酵母要氧气，长不起来。
     */
    public static final Kind PICKLE = new Kind(LACTIC, 72, 0.3, 0.15);
    /** 同上，可是缸口敞着：菜露在卤水面上，霉和产膜酵母占着空气的便宜，比盐压下去的还凶。 */
    public static final Kind PICKLE_OPEN = new Kind(LACTIC, 72, 1.2, 0.15);

    /** 过了 hours 小时，这段时间的温度是 airK。按一小时一步走，所以隔多久算都一样。 */
    public static Batch step(Batch batch, Kind kind, double airK, double hours) {
        double good = batch.good, bad = batch.bad, done = batch.done;
        double goodRate = kind.good.rate(airK), badRate = SPOILAGE.rate(airK) * kind.salted;
        double ln10 = Math.log(10);
        for (double left = hours; left > 1e-9; left -= 1) {
            double dt = Math.min(1, left);
            double room = Math.max(0, 1 - (Math.pow(10, good) + Math.pow(10, bad)) / Math.pow(10, FULL));
            double stop = 1 - Math.min(1, done) * (1 - kind.madeStops);
            good = Math.min(FULL, good + goodRate * room * dt / ln10);
            bad = Math.min(FULL, bad + badRate * stop * room * dt / ln10);
            // The work goes as the share of the crock the wanted germ holds, and as fast as it grows at this warmth.
            double share = Math.pow(10, good - FULL);
            done = Math.min(1, done + share * (goodRate / kind.good.perHour) * dt / kind.hours);
        }
        return new Batch(good, bad, done);
    }

    // ---- 起头

    /** 接种：留下的酵母、乳清（老汤）五个数量级以上；只靠空气和麦皮上落的野菌。 */
    public static final double PITCHED = 6.5, WILD = 1.5;
    /** 烫过的缸几乎没菌；用过没洗的缸壁上一层乳清、麦汁的残渣，兑进去一毫升合十万。 */
    public static final double SCALDED = 0, DIRTY = 5;
    /** 刚挤的奶，每毫升一千个杂菌上下；放久了、天热了往上涨。 */
    public static final double FRESH_MILK = 3;

    private Culture() {}
}
