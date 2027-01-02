package com.trtr.process;

/**
 * 道路（docs/021 五"道路""码头"）。纯数值。
 *
 * <p>路分三等：夯土、碎石、石板。居民在路上走得快（速度系数），所以车夫一趟的时间短。运费从走多久、载多重里来（{@link Freight}）。
 */
public final class RoadRules {
    public enum Surface {
        NONE(1.0, 0.0), EARTH(1.15, 1.0 / 3), GRAVEL(1.3, 2.0 / 3), PAVED(1.5, 1.0);

        private final double speed;
        private final double quality;

        Surface(double speed, double quality) {
            this.speed = speed;
            this.quality = quality;
        }

        /** 在这种路面上行走的速度是野地的几倍。 */
        public double speed() {
            return speed;
        }

        /** 这种路面的质量，0（没有路）～1（石板路）。 */
        public double quality() {
            return quality;
        }
    }

    /** 野地里走一格要的刻数（居民的步速）。 */
    public static final double TICKS_PER_BLOCK = 4.6;
    /** 水路：船比走路快这么多倍，不看路面。 */
    public static final double WATER_SPEED = 2.5;

    /** 陆路一趟的刻数：distance 格，沿途路面的平均速度系数 meanSpeed。 */
    public static int tripTicks(double distance, double meanSpeed) {
        return (int) Math.ceil(distance * TICKS_PER_BLOCK / Math.max(1.0, meanSpeed));
    }

    /** 水路一趟的刻数。 */
    public static int boatTicks(double distance) {
        return (int) Math.ceil(distance * TICKS_PER_BLOCK / WATER_SPEED);
    }

    /** 驳船空着、满着拖行的速度，格/刻（和 barge.BargeEntity 拖着走的速度一样）。 */
    public static final double BARGE_EMPTY = 0.30;
    public static final double BARGE_LADEN = 0.22;

    /** 108 格寻常货物约八吨：装这么重时就是满船的速度，再重再慢。 */
    public static final double BARGE_LOAD_KG = 8000;

    /** 装着 kg 千克货的驳船拖行多快，格/刻。 */
    public static double bargeSpeed(double kg) {
        return BARGE_EMPTY * HaulageRules.pace(kg, BARGE_LOAD_KG, 1 - BARGE_LADEN / BARGE_EMPTY);
    }

    /** 船工往驳船上最多装这么重。 */
    public static double bargeBest() {
        return HaulageRules.best(BARGE_LOAD_KG, 1 - BARGE_LADEN / BARGE_EMPTY);
    }

    /** 驳船走一趟的刻数；kg 是货重。比空身坐小船慢，可是一趟装 108 格。 */
    public static int bargeTicks(double distance, double kg) {
        return (int) Math.ceil(distance / bargeSpeed(kg));
    }

    /** 平均质量是 quality 的一条路，滚动阻力占重量的几成：夹在两等路面中间的按比例取。 */
    public static double rolling(double quality) {
        Surface[] all = Surface.values();
        for (int k = 1; k < all.length; k++) {
            Surface worse = all[k - 1], better = all[k];
            if (quality > better.quality && k < all.length - 1) continue;
            double share = Math.clamp((quality - worse.quality) / (better.quality - worse.quality), 0, 1);
            return EngineRules.rolling(worse) + share * (EngineRules.rolling(better) - EngineRules.rolling(worse));
        }
        return EngineRules.rolling(Surface.NONE);
    }

    /** 牛车走长路的刻数：看路、看套的什么牲口、货有多重，和真的走在路上一样。 */
    public static int cartTicks(double distance, double roadQuality, Muscle.Beast beast, double kg) {
        return (int) Math.ceil(20 * distance / HaulageRules.cartSpeed(rolling(roadQuality), beast, kg));
    }

    private RoadRules() {}
}
