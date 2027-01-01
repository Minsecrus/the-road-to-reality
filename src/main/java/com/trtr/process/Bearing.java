package com.trtr.process;

/**
 * 一副滑动轴承（docs/018 磨损与检修）：轴颈压在瓦上转，中间一层油。油一点点滴走，快干了就叫，干了就发热、磨；
 * 瓦磨薄了轴就晃，油留不住，漏得更快，越磨越快，最后磨穿，轴掉下来。规则都是 {@link Wear} 的。
 */
public final class Bearing {
    /** 各种轴颈取一个粗细，米。 */
    public static final double JOURNAL_RADIUS = 0.035;

    /**
     * 两种做法。木机器是铁轴颈架在硬木瓦里，抹一团牛油；铁机器是铜瓦或巴氏合金瓦，下面一小池油，轴上套一只油环把油带上来
     * （1880 年代以后天轴都这样做），油留得久。
     */
    public enum Make {
        /** 一格橡木轴 770 N 压在 5 cm 见方的瓦上；水车匠一周抹一次油。瓦磨下去半厘米，轮子就要蹭槽。 */
        WOOD(0.31e6, 0.31e6, 5e-3, Shafting.MILL, 7),
        /** 一格铁轴 450 N；机器带上活，齿轮和皮带把轴往一边压，设计比压 0.3 MPa 上下。巴氏合金一般浇一毫米半厚。 */
        METAL(0.063e6, 0.3e6, 1.5e-3, Shafting.LINE, 30);

        /** 空转和带着活时的比压，Pa。 */
        final double idle, loaded;
        /** 瓦能磨掉多厚，米。 */
        public final double limit;
        /** 转一弧度滴走多少油，mL。 */
        final double drip;

        Make(double idle, double loaded, double limit, double speed, double days) {
            this.idle = idle;
            this.loaded = loaded;
            this.limit = limit;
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
    /** 滚动轴承：钢珠滚着走，摩擦小一个量级，脂封在里面。 */
    private static final double ROLLING_FRICTION = 0.2, ROLLING_WEAR = 0.1, ROLLING_DRIP = 0.25;

    /**
     * 装着的瓦。
     *
     * @param hardness 软的那一边多硬，级
     * @param rolling  是滚动轴承
     */
    public record Shell(double hardness, boolean rolling) {
        /** 机器出厂的瓦：木瓦按试验的比磨损取，和青铜是一个量级。 */
        public static final Shell STOCK = new Shell(3, false);
    }

    /**
     * 此刻的样子。
     *
     * @param play    瓦磨下去多少，米
     * @param oilMb   还有多少油
     * @param mineral 是矿物油：膜撑得开；牛油和植物油只抹住表面
     * @param offMm   轴线偏了多少
     */
    public record State(double play, double oilMb, boolean mineral, double offMm) {
        /** 新做的，抹好了牛油。 */
        public static final State FRESH = new State(0, OIL_MB, false, 0);

        /** 磨掉了几成。 */
        public double share(Make make) {
            return play / make.limit;
        }

        /** 油膜断了几成。 */
        public double dryness() {
            return Wear.clamp(1 - oilMb / (SCARCE * OIL_MB));
        }
    }

    /** 摩擦是刚抹好牛油时的几倍：干了、磨松了、歪了都要多费力，换成矿物油省一半。 */
    public static double friction(State state, Make make, Shell shell) {
        double off = state.offMm / OFF_DOUBLES_MM;
        return Wear.friction(state.mineral, state.dryness()) / Wear.GREASED_FRICTION * (shell.rolling ? ROLLING_FRICTION : 1)
                * (1 + Wear.clamp(state.share(make))) * (1 + off * off);
    }

    /** 转久了比周围热几度。 */
    public static double warming(State state, Make make, Shell shell, double speed, boolean loaded) {
        return Wear.warming(friction(state, make, shell) * Wear.GREASED_FRICTION, loaded ? make.loaded : make.idle, speed * JOURNAL_RADIUS);
    }

    /** 以 speed（rad/s）转一秒。loaded：它在出力或吃力，不只是跟着转。 */
    public static State second(State state, Make make, Shell shell, double speed, boolean loaded, double ambientK) {
        if (speed <= 0) return state;
        double share = Wear.clamp(state.share(make)), off = state.offMm / OFF_DOUBLES_MM;
        double kelvin = ambientK + warming(state, make, shell, speed, loaded);
        double rubbed = Wear.rubbed(Wear.coefficient(state.mineral, state.dryness()), Wear.pascals(shell.hardness),
                loaded ? make.loaded : make.idle, speed * JOURNAL_RADIUS, kelvin) * (shell.rolling ? ROLLING_WEAR : 1) * (1 + off * off);
        double dripped = make.drip * speed * (shell.rolling ? ROLLING_DRIP : 1) * (1 + (LEAKING - 1) * share * share);
        return new State(state.play + rubbed, Math.max(0, state.oilMb - dripped), state.mineral, state.offMm);
    }

    private Bearing() {}
}
