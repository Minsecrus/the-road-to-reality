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

    // —— 蒸汽机车 ——
    /** 机车自重、空矿车、装满的矿车，吨。 */
    public static final double LOCOMOTIVE_TONNES = 4;
    public static final double CART_TONNES = 0.5;
    public static final double CARGO_TONNES = 2;
    /** 滚动阻力占重量的比例；坡道按一成的坡算阻力（游戏里的轨道坡是 45 度，照实算谁也上不去）。 */
    public static final double ROLLING = 0.01;
    public static final double GRADE = 0.1;
    /** 黏着系数：轮子抓得住的牵引力是自重的四分之一，再大就打滑。 */
    public static final double ADHESION = 0.25;
    public static final double LOCOMOTIVE_WATTS = 30_000;
    /** 闸和加速的快慢，格/秒²。加速按算出来的两倍给。 */
    public static final double BRAKE = 4;
    private static final double GRAVITY = 9.81;

    /** 最大牵引力，kN：低速受黏着限制，高速受功率限制。 */
    public static double tractiveForce(double speed) {
        double adhesion = LOCOMOTIVE_TONNES * GRAVITY * ADHESION;
        return Math.min(adhesion, LOCOMOTIVE_WATTS / 1000 / Math.max(0.1, Math.abs(speed)));
    }

    /**
     * 列车的加速度，格/秒²。
     *
     * @param drive      -1～1，汽门：正是往前
     * @param speed      现在的速度，格/秒，往前为正
     * @param tonnes     全列的重量
     * @param climbing   全列里上坡的吨数减下坡的吨数（按往前的方向）
     */
    public static double trainAcceleration(double drive, double speed, double tonnes, double climbing) {
        double force = drive * tractiveForce(speed) - climbing * GRAVITY * GRADE;
        double drag = tonnes * GRAVITY * ROLLING;
        if (Math.abs(speed) > 0.01) force -= Math.signum(speed) * drag;
        else if (Math.abs(force) <= drag) return 0;
        else force -= Math.signum(force) * drag;
        return 2 * force / tonnes;
    }

    private HaulageRules() {}
}
