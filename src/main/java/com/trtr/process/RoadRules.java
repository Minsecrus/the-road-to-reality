package com.trtr.process;

/**
 * 道路与运费（docs/021 五"道路""码头"，四"行商报价随道路等级下降"）。纯数值。
 *
 * <p>路分三等：夯土、碎石、石板。居民在路上走得快（速度系数），所以车夫一趟的时间短；
 * 行商的运费系数随聚落道路的质量（0～1）下降，有码头再打折。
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
    /** 道路修到头，运费里"路远"的那部分最多省掉这么多。 */
    public static final double ROAD_SAVING = 0.6;
    /** 有码头，剩下的运费再打这个折。 */
    public static final double DOCK_FACTOR = 0.7;
    /** 铁路（docs/021 邻近聚落"修铁路连接，运费趋近于零"）：运费系数直接压到这个值，往返时间减半。 */
    public static final double RAIL_FREIGHT = 1.05;
    public static final double RAIL_TIME_FACTOR = 0.5;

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

    /** 驳船走一趟的刻数；load 是装了几成，0～1。比空身坐小船慢，可是一趟装 108 格。 */
    public static int bargeTicks(double distance, double load) {
        double part = Math.max(0, Math.min(1, load));
        return (int) Math.ceil(distance / (BARGE_EMPTY + (BARGE_LADEN - BARGE_EMPTY) * part));
    }

    /** 牛车走长路的刻数：野地里 {@link HaulageRules#OX_SPEED}，石板路全程快到 2.2 倍，中间按道路质量。 */
    public static int cartTicks(double distance, double roadQuality) {
        double quality = Math.max(0, Math.min(1, roadQuality));
        double factor = 1 + (HaulageRules.roadFactor(Surface.PAVED) - 1) * quality;
        return (int) Math.ceil(20 * distance / (HaulageRules.OX_SPEED * factor));
    }

    /** 同上，算上套的是牛是马、装了几成（0～1），和真的走在路上一样。 */
    public static int cartTicks(double distance, double roadQuality, boolean horse, double load) {
        return (int) Math.ceil(cartTicks(distance, roadQuality) / ((horse ? HaulageRules.HORSE_FACTOR : 1)
                * (1 - HaulageRules.LOAD_SLOWDOWN * Math.max(0, Math.min(1, load)))));
    }

    /**
     * 行商的运费系数：没有路时是 base（≥ 1），道路质量每提高一分省一分，石板路省到头；有码头再打折；
     * 有铁路直接是 {@link #RAIL_FREIGHT}。永不低于 1。
     *
     * @param roadQuality 聚落道路的质量，0～1
     */
    public static double freight(double base, double roadQuality, boolean dock, boolean rail) {
        if (rail) return RAIL_FREIGHT;
        return freight(base, roadQuality, dock);
    }

    /**
     * 行商的运费系数：没有路时是 base（≥ 1），道路质量每提高一分省一分，石板路省到头；有码头再打折。永不低于 1。
     *
     * @param roadQuality 聚落道路的质量，0～1
     */
    public static double freight(double base, double roadQuality, boolean dock) {
        double quality = Math.max(0, Math.min(1, roadQuality));
        double extra = (base - 1) * (1 - ROAD_SAVING * quality) * (dock ? DOCK_FACTOR : 1);
        return 1 + Math.max(0, extra);
    }

    private RoadRules() {}
}
