package com.trtr.process;

/**
 * 轴承里的油，和轴正不正（docs/018 磨损与检修）。油一点点滴走，快干了就叫，干了就费力、发热、磨得飞快。
 * 松紧、发热和抱死是 {@link Fits.Bearing} 的事，磨多快由 {@link Wear} 定，这里说的是两样中间那层油。
 */
public final class Oiling {
    /** 各种轴颈取一个粗细，米。 */
    public static final double JOURNAL_RADIUS = Fits.JOURNAL_MM / 2000;

    /**
     * 两种做法。木机器是铁轴颈架在硬木瓦里，抹一团牛油；铁机器是铜瓦或巴氏合金瓦，下面一小池油，轴上套一只油环把油带上来
     * （1880 年代以后天轴都这样做），油留得久。
     */
    public enum Make {
        /** 一格橡木轴 770 N 压在 5 cm 见方的瓦上；水车匠一周抹一次油。木瓦厚，间隙也留得大，都按铁机器的五倍算。 */
        WOOD(0.31e6, 0.31e6, 5, Shafting.MILL, 7),
        /** 一格铁轴 450 N；机器带上活，齿轮和皮带把轴往一边压，设计比压 0.3 MPa 上下。 */
        METAL(0.063e6, 0.3e6, 1, Shafting.LINE, 30);

        /** 空转和带着活时的比压，Pa。 */
        private final double idle, loaded;
        /** 间隙和许可的磨损是铁机器的几倍；{@link Fits} 里的微米数乘它才是真的。 */
        public final double scale;
        /** 转一弧度滴走多少油，mL。 */
        private final double drip;

        Make(double idle, double loaded, double scale, double speed, double days) {
            this.idle = idle;
            this.loaded = loaded;
            this.scale = scale;
            this.drip = OIL_MB / (days * 24 * MedicineRules.SECONDS_PER_HOUR * speed);
        }
    }

    /** 一副轴承存得住多少油，mL。 */
    public static final double OIL_MB = 50;
    /** 剩下不到这么多，油膜就时断时续。 */
    private static final double SCARCE = 0.25;
    /** 瓦磨穿的时候，油漏得比新的快几倍。 */
    private static final double LEAKING = 10;
    /** 偏这么多毫米，轴每转一圈就多弯一回：摩擦和磨损都加一倍。 */
    private static final double OFF_DOUBLES_MM = 0.5;
    /** 耳朵和粉笔分得出来的最小的偏，毫米。 */
    public static final double OFF_SEEN_MM = 0.15;
    /** 滚动轴承：钢珠滚着走，摩擦小一个量级，磨得慢，脂封在里面。 */
    private static final double ROLLING_FRICTION = 0.2, ROLLING_WEAR = 0.1, ROLLING_DRIP = 0.25;

    /**
     * 此刻的样子。
     *
     * @param oilMb   还有多少油
     * @param mineral 是矿物油：膜撑得开；牛油和植物油只抹住表面
     * @param offMm   轴线偏了多少
     * @param rolling 装着滚动轴承
     */
    public record State(double oilMb, boolean mineral, double offMm, boolean rolling) {
        /** 新做的，抹好了牛油，轴是正的。 */
        public static final State FRESH = new State(OIL_MB, false, 0, false);

        public State withOil(double mb, boolean mineral) {
            return new State(mb, mineral, offMm, rolling);
        }

        public State withOff(double mm) {
            return new State(oilMb, mineral, mm, rolling);
        }

        /** 油膜断了几成。 */
        public double dryness() {
            return Wear.clamp(1 - oilMb / (SCARCE * OIL_MB));
        }

        private double bending() {
            double off = offMm / OFF_DOUBLES_MM;
            return 1 + off * off;
        }

        /** 摩擦是刚抹好牛油、轴也正的时候的几倍：干了、歪了都多费力，换成矿物油省一半。 */
        public double friction() {
            return Wear.friction(mineral, dryness()) / Wear.GREASED_FRICTION * (rolling ? ROLLING_FRICTION : 1) * bending();
        }

        /** Archard 的 k。 */
        public double coefficient() {
            return Wear.coefficient(mineral, dryness()) * (rolling ? ROLLING_WEAR : 1);
        }

        /** 以 speed（rad/s）转一秒，一副纯铜的瓦磨掉多少，{@link Fits} 的微米。loaded：它在出力或吃力，不只是跟着转。 */
        public double rubbed(Make make, double speed, boolean loaded, double kelvin) {
            return 1e6 / make.scale * bending() * Wear.rubbed(coefficient(), Wear.pascals(Wear.COPPER), loaded ? make.loaded : make.idle, speed * JOURNAL_RADIUS, kelvin);
        }

        /** 转过一秒以后还剩的油；worn 是瓦磨掉了几成，越旷漏得越快。 */
        public State dripped(Make make, double speed, double worn) {
            double share = Wear.clamp(worn), gone = make.drip * speed * (rolling ? ROLLING_DRIP : 1) * (1 + (LEAKING - 1) * share * share);
            return withOil(Math.max(0, oilMb - gone), mineral);
        }
    }

    private Oiling() {}
}
