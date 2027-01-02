package com.trtr.process;

/** 车辆的数值（docs/018 固体物流“运输的实现状态”）。纯数值。 */
public final class HaulageRules {
    /** 牛车：牲口到车轴的距离，格。 */
    public static final double SHAFT = 2.2;
    public static final double WHEEL_RADIUS = 0.75;
    private static final double GRAVITY = 9.81;
    /** 空牛车、空独轮车自己多重。 */
    private static final double CART_KG = 250, BARROW_KG = 30;

    /** 在滚动阻力占重量 rolling 的路上（{@link EngineRules#rolling}）拖着 kg 千克走，要多大的劲，N。 */
    private static double draught(double rolling, double kg) {
        return rolling * kg * GRAVITY;
    }

    /** 装着 kg 千克货的车走多快，格/秒。阻力是重量的一个比例，所以路越烂、货越重越慢。 */
    public static double cartSpeed(double rolling, Muscle.Beast beast, double kg) {
        return Muscle.STRIDE * beast.paceAgainst(draught(rolling, CART_KG + kg));
    }

    /** 这样的路上装多少合适，千克：拉起来正好是它拉得住一整天的那个力。一天运得最多的也就在这附近，再多就慢得不划算了。 */
    public static double cartBest(double rolling, Muscle.Beast beast) {
        return Math.max(0, beast.pull / (rolling * GRAVITY) - CART_KG);
    }

    /** 推着装了 kg 千克的独轮车，快慢是空手走的几成。 */
    public static double barrowPace(double rolling, double kg) {
        return Muscle.Beast.MAN.paceAgainst(draught(rolling, BARROW_KG + kg)) / Muscle.Beast.MAN.paceAgainst(0);
    }

    /** 推着它走一米做多少功，J。 */
    public static double barrowJoules(double rolling, double kg) {
        return Math.min(draught(rolling, BARROW_KG + kg), 2 * Muscle.Beast.MAN.pull);
    }

    /**
     * 驳船：拖船的劲越大走得越慢，快慢大致随重量一条直线降下来。所以超载不划算：装到走不动的一半，一天运得最多（{@link #best}）。
     * rated 是慢掉 drag 那么多时的载重。
     */
    public static double pace(double kg, double rated, double drag) {
        return Math.max(0.05, 1 - drag * Math.max(0, kg) / rated);
    }

    /** 一天里运得最多的装载量。 */
    public static double best(double rated, double drag) {
        return rated / drag / 2;
    }

    /**
     * 把一公斤货从车上搬进库里，人要出多少功，J。抬起一米五只要十五焦，其余花在弯腰起身、空着手走回去上：码头、车站的装卸工
     * 一个班搬十五吨上下，照一个人一天使得出的功（{@link Muscle}）摊下来就是这么多。
     */
    private static final double HANDLING_JOULES_PER_KG = 150;
    private static final double WORK_SECONDS = Freight.WORK_HOURS * 3600;
    private static final int LEAST_TICKS = 20;
    /** 一口气装卸这么重，歇口气再来：半吨，二十来秒。 */
    public static final double SPELL_KG = 500;

    /** 一个人把 kg 千克货装上车、卸下车要多少刻：看多重，不看几件、装在什么里。推车、摇曲柄的也是这一个人，一样大的力气。 */
    public static int handlingTicks(double kg) {
        double share = kg * HANDLING_JOULES_PER_KG / (Muscle.Beast.MAN.watts() * WORK_SECONDS); // of a day's work
        return (int) Math.max(LEAST_TICKS, Math.ceil(share * Freight.WORKDAY_TICKS));
    }

    /** 吊车把货提过船舷、车帮的高度，米；滑轮和绞盘吃掉的。 */
    private static final double LIFT_METRES = 4, HOIST_EFFICIENCY = 0.6;
    /** 甩臂、挂钩、摘钩。 */
    public static final int SLEW_SECONDS = 4;

    /** 吊起 kg 千克货，轴上要送来多少焦。 */
    public static double liftJoules(double kg) {
        return Muscle.hoisting(kg, LIFT_METRES, HOIST_EFFICIENCY);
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
     * 木头在铁轮上干磨（{@link Wear}）：磨去的体积 = k × 压力 × 滑过的路 ÷ 硬度，刹掉的动能 = 摩擦系数 × 压力 × 路，
     * 所以磨多少只看刹掉多少动能，每兆焦约 0.4 立方厘米。四块闸瓦各磨得掉四百立方厘米。
     */
    private static final double WORN_CM3_PER_MEGAJOULE = 0.4, SHOES_CM3 = 1600;

    /** 刹掉 joules 焦，一副闸瓦磨掉几成。 */
    public static double shoeWear(double joules) {
        return joules * Wear.CLOCK / 1e6 * WORN_CM3_PER_MEGAJOULE / SHOES_CM3;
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
