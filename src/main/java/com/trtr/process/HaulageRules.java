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
    /** 54 格寻常货物（每件一公斤多）约四吨。装这么重时慢两成。 */
    public static final double CART_LOAD_KG = 4000;
    private static final double CART_DRAG = 0.2;
    /** 再重也还能一点一点挪，不会钉在原地。 */
    private static final double CREEP = 0.05;

    /** 车轮比脚更吃路面：石板路上是野地的两倍多。 */
    public static double roadFactor(RoadRules.Surface surface) {
        return switch (surface) {
            case NONE -> 1.0;
            case EARTH -> 1.5;
            case GRAVEL -> 1.85;
            case PAVED -> 2.2;
        };
    }

    /**
     * 人和牲口使的劲越大走得越慢，劲用到头就走不动：快慢大致随重量一条直线降下来。
     * 所以超载不划算：装到走不动的一半，一天运得最多（{@link #best}）。rated 是慢掉 drag 那么多时的载重。
     */
    public static double pace(double kg, double rated, double drag) {
        return Math.max(CREEP, 1 - drag * Math.max(0, kg) / rated);
    }

    /** 一天里运得最多的装载量。 */
    public static double best(double rated, double drag) {
        return rated / drag / 2;
    }

    /** 装着 kg 千克货时的快慢，空车是 1。 */
    public static double cartPace(double kg) {
        return pace(kg, CART_LOAD_KG, CART_DRAG);
    }

    /** 车夫往牛车上最多装这么重。 */
    public static double cartBest() {
        return best(CART_LOAD_KG, CART_DRAG);
    }

    /** 车速，格/秒；kg 是货重。 */
    public static double cartSpeed(RoadRules.Surface surface, boolean horse, double kg) {
        return OX_SPEED * (horse ? HORSE_FACTOR : 1) * roadFactor(surface) * cartPace(kg);
    }

    /** 独轮车装满寻常货物（18 格，一吨三）时慢三成，路上推得动。 */
    private static final double BARROW_LOAD_KG = 1300, BARROW_DRAG = 0.3;

    public static double barrowPace(double kg) {
        return pace(kg, BARROW_LOAD_KG, BARROW_DRAG);
    }

    /** 一个人一天扛十五吨上下，是码头、车站装卸工一个班的常数；一个班十分钟，合一秒二十五公斤。 */
    private static final double HANDLED_KG_PER_TICK = 15_000 / Freight.WORKDAY_TICKS;
    private static final int LEAST_TICKS = 20;

    /** 一个人把 kg 千克货装上车、卸下车要多少刻：看多重，不看几件、装在什么里。 */
    public static int handlingTicks(double kg) {
        return (int) Math.max(LEAST_TICKS, Math.ceil(kg / HANDLED_KG_PER_TICK));
    }

    /** 吊车把货提过船舷、车帮的高度，米；滑轮和绞盘吃掉的。 */
    private static final double LIFT_METRES = 4, HOIST_EFFICIENCY = 0.6;
    /** 甩臂、挂钩、摘钩。 */
    public static final int SLEW_SECONDS = 4;

    /** 吊起 kg 千克货，轴上要送来多少焦。 */
    public static double liftJoules(double kg) {
        return kg * GRAVITY * LIFT_METRES / HOIST_EFFICIENCY;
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
    /** 机车自重、空矿车、坐在车里的人，吨。货有多重由 component.Weights 算。 */
    public static final double LOCOMOTIVE_TONNES = 4;
    public static final double CART_TONNES = 0.5;
    public static final double RIDER_TONNES = 0.08;
    /** 滚动阻力占重量的比例；坡道按一成的坡算阻力（游戏里的轨道坡是 45 度，照实算谁也上不去）。 */
    public static final double ROLLING = 0.01;
    public static final double GRADE = 0.1;
    /** 黏着系数：轮子抓得住的牵引力是自重的四分之一，再大就打滑。 */
    public static final double ADHESION = 0.25;
    private static final double GRAVITY = 9.81;
    /** 算出来的加速、减速都按两倍给：线路比真的短得多。 */
    private static final double HASTE = 2;

    /** 轮子抓得住的牵引力，kN；再大就打滑。 */
    public static double adhesion() {
        return LOCOMOTIVE_TONNES * GRAVITY * ADHESION;
    }

    /** 最大牵引力，kN：低速受黏着限制，高速受功率限制。watts 是机器此刻拿得出的功率。 */
    public static double tractiveForce(double speed, double watts) {
        return Math.min(adhesion(), watts / 1000 / Math.max(0.1, Math.abs(speed)));
    }

    /** 静止的列车动起来要多大的力，kN。 */
    public static double resistance(double tonnes, double climbing) {
        return climbing * GRAVITY * GRADE + tonnes * GRAVITY * ROLLING;
    }

    /**
     * 踩着闸过 seconds 秒以后的速度，格/秒，往前为正。坡太陡、车太重，闸就抱不住，列车往下溜。
     *
     * @param grip 抱着轨的轮子合起来顶多少吨：机车自己的轮子、装了闸的矿车（{@link #SHOES}）、站在没通电的动力铁轨上的每一辆
     *             （{@link #ADHESION}，铁轨从两边夹住它）。没闸的矿车只添重量，所以车越多停得越慢
     */
    public static double braked(double speed, double tonnes, double grip, double climbing, double seconds) {
        double downhill = -climbing * GRAVITY * GRADE;
        grip = (grip + tonnes * ROLLING) * GRAVITY;
        if (speed == 0 && Math.abs(downhill) <= grip) return 0;
        double way = speed != 0 ? Math.signum(speed) : Math.signum(downhill);
        double next = speed + HASTE * (downhill - way * grip) / tonnes * seconds;
        return next * way <= 0 && Math.abs(downhill) <= grip ? 0 : next;
    }

    /** 装了闸的矿车，闸瓦抱得住的力是车重的多少：早年的木闸瓦压着铁轮，压力用到车重的六成不到，摩擦系数两成半。 */
    public static final double SHOES = 0.14;

    /** 照这样刹下去还要走多远，格；刹不住是正无穷。参数同 {@link #braked}。 */
    public static double stoppingDistance(double speed, double tonnes, double grip, double climbing) {
        double slowing = HASTE * ((grip + tonnes * ROLLING) + Math.signum(speed) * climbing * GRADE) * GRAVITY / tonnes;
        return slowing <= 0 ? Double.POSITIVE_INFINITY : speed * speed / 2 / slowing;
    }

    /**
     * 木头在铁轮上磨：磨去的体积 = k × 压力 × 滑过的路 ÷ 硬度，刹掉的动能 = 摩擦系数 × 压力 × 路，所以磨多少只看刹掉多少动能，
     * 每兆焦约 0.4 立方厘米。四块闸瓦各磨得掉四百立方厘米。时间按世界的钟折，和别的磨损一样。
     */
    private static final double WORN_CM3_PER_MEGAJOULE = 0.4, SHOES_CM3 = 1600;
    private static final double CLOCK = 3600 / MedicineRules.SECONDS_PER_HOUR;

    /** 刹掉 joules 焦，一副闸瓦磨掉几成。 */
    public static double shoeWear(double joules) {
        return joules * CLOCK / 1e6 * WORN_CM3_PER_MEGAJOULE / SHOES_CM3;
    }

    /** 一辆车撞出轨道要吃掉多少动能，千焦每吨：车轮爬过一个轮缘，再在道砟上犁几米。 */
    public static final double DERAIL_KJ_PER_TONNE = 15;

    /**
     * 列车的加速度，格/秒²。
     *
     * @param drive      -1～1，汽门：正是往前
     * @param speed      现在的速度，格/秒，往前为正
     * @param tonnes     全列的重量
     * @param climbing   全列里上坡的吨数减下坡的吨数（按往前的方向）
     * @param watts      机器此刻拿得出的功率
     */
    public static double trainAcceleration(double drive, double speed, double tonnes, double climbing, double watts) {
        double force = drive * tractiveForce(speed, watts) - climbing * GRAVITY * GRADE;
        double drag = tonnes * GRAVITY * ROLLING;
        if (Math.abs(speed) > 0.01) force -= Math.signum(speed) * drag;
        else if (Math.abs(force) <= drag) return 0;
        else force -= Math.signum(force) * drag;
        return HASTE * force / tonnes;
    }

    private HaulageRules() {}
}
