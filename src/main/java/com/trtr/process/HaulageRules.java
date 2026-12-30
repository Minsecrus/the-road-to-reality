package com.trtr.process;

/** 车辆的数值（docs/018 固体物流“运输的实现状态”）。纯数值。 */
public final class HaulageRules {
    /** 牛车：牲口到车轴的距离，格。 */
    public static final double SHAFT = 2.2;
    public static final double WHEEL_RADIUS = 0.75;
    /** 牛拉空车在野地里的速度，格/秒；路好时乘 {@link #roadFactor}。人步行 4.3。 */
    public static final double OX_SPEED = 2.2;
    /** 马比牛快。 */
    public static final double HORSE_FACTOR = 1.5;
    /** 装满时慢这么多。 */
    public static final double LOAD_SLOWDOWN = 0.2;

    /** 车轮比脚更吃路面：石板路上是野地的两倍多。 */
    public static double roadFactor(RoadRules.Surface surface) {
        return switch (surface) {
            case NONE -> 1.0;
            case EARTH -> 1.5;
            case GRAVEL -> 1.85;
            case PAVED -> 2.2;
        };
    }

    /** 车速，格/秒。load 是装了几成，0～1。 */
    public static double cartSpeed(RoadRules.Surface surface, boolean horse, double load) {
        return OX_SPEED * (horse ? HORSE_FACTOR : 1) * roadFactor(surface) * (1 - LOAD_SLOWDOWN * Math.max(0, Math.min(1, load)));
    }

    /**
     * 要让动物走到 speed 格/秒，移动速度属性该是多少。平地上每刻速度约是推力的 2.16 倍；
     * 自己走的动物推力是属性的平方，被人骑着时就是属性本身。
     */
    public static double walkAttribute(double speed, boolean ridden) {
        double perTick = speed / 20 / 2.16;
        return ridden ? perTick : Math.sqrt(perTick);
    }

    private HaulageRules() {}
}
