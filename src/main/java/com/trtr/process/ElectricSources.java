package com.trtr.process;

/**
 * 电源的数值规则（docs/014 M4c 电源）：伏打电堆、丹尼尔电池、铅酸蓄电池、水轮机。
 * 发电机与电动机的 85% 在 network.ElectricSettlement 里。
 */
public final class ElectricSources {
    // ---- voltaic pile: 0.8 V per pair, polarises quickly

    public static final double PILE_PAIR_VOLTS = 0.8;
    /** 新电堆能给的功率，W。 */
    public static final double PILE_WATTS = 10;
    /** 带负载时每秒剩下的输出比例：约 10 秒减半（氢气泡盖住铜片）。 */
    public static final double PILE_POLARISE = Math.pow(0.5, 1.0 / 10);
    /** 歇着时每秒恢复的比例。 */
    public static final double PILE_RECOVER = 0.05;
    /** 低于这个比例算"已经极化"。 */
    public static final double PILE_SPENT = 0.05;
    /** 一座电堆里装得下的锌，mol：一锭。 */
    public static final double PILE_ZINC_MOL = 10;

    /** 电堆的输出比例走一秒。 */
    public static double pileFactor(double factor, boolean loaded) {
        return loaded ? factor * PILE_POLARISE : Math.min(1, factor + (1 - factor) * PILE_RECOVER);
    }

    // ---- Daniell cell: 1.1 V, steady, eats zinc and copper sulfate

    public static final double DANIELL_VOLTS = 1.1;
    public static final double DANIELL_WATTS = 30;
    /** 素烧陶隔筒里能装的硫酸铜溶液，mB。 */
    public static final double DANIELL_CAPACITY_MB = 1000;
    public static final double DANIELL_ZINC_MOL = 20;

    /** 原电池放出 joules 的电要消耗的锌，mol（Zn → Zn²⁺ + 2e）。丹尼尔电池同时消耗等量的 CuSO4。 */
    public static double zincFor(double joules, double cellVolts) {
        return joules / (2 * Electrolysis.COULOMBS_PER_MOL * cellVolts);
    }

    // ---- lead-acid: 2.05 V, 200 kJ per block, 75% round trip

    public static final double LEAD_ACID_VOLTS = 2.05;
    public static final double LEAD_ACID_JOULES = 200_000;
    /** 37% 的硫酸；灌进去的酸至少要这么浓（质量分数）。 */
    public static final double LEAD_ACID_ELECTROLYTE = 0.37;
    public static final double LEAD_ACID_MIN_ACID = 0.30;
    public static final double LEAD_ACID_FILL_MB = 250;
    /** 充电时每块蓄电池最多吃的功率，W；发电机按它估计要多发多少。 */
    public static final double LEAD_ACID_CHARGE_WATTS = 2000;

    /** 往返效率：充进去 joules，能放出来多少。 */
    public static double roundTrip(double joules) {
        return joules * com.trtr.network.ElectricSettlement.BATTERY_EFFICIENCY;
    }

    // ---- water turbine: 20–100 kW by head and flow

    public static final double TURBINE_MIN_WATTS = 20_000;
    public static final double TURBINE_MAX_WATTS = 100_000;
    public static final int TURBINE_MAX_HEAD = 16;
    public static final int TURBINE_MAX_FLOW = 8;
    /** 每格水头、每份流量的功率，W：16 格 × 8 份正好 100 kW。 */
    public static final double TURBINE_WATTS_PER_HEAD_FLOW = TURBINE_MAX_WATTS / (TURBINE_MAX_HEAD * TURBINE_MAX_FLOW);

    /**
     * 水轮机功率 = 水头 × 流量 × 781 W。水头是压力钢管的格数（最多 16），流量是坝后水源的份数（最多 8）。
     * 算出来不到 20 kW 的水不够让转轮转起来，功率为零；封冻时为零。
     */
    public static double turbineWatts(int head, int flow, boolean frozen) {
        if (frozen) return 0;
        double watts = TURBINE_WATTS_PER_HEAD_FLOW * Math.min(head, TURBINE_MAX_HEAD) * Math.min(flow, TURBINE_MAX_FLOW);
        return watts < TURBINE_MIN_WATTS ? 0 : Math.min(watts, TURBINE_MAX_WATTS);
    }

    // ---- dynamo and motor ratings

    /** 直流发电机最多吃的轴功率，W。 */
    public static final double DYNAMO_SHAFT_WATTS = 120_000;
    /** 电动机最多出的轴功率，W。 */
    public static final double MOTOR_SHAFT_WATTS = 10_000;

    /** 电解铜绕组的铜损、普通熟铁铁芯的铁损，各占功率的比例：合起来是 15%，效率 85%。 */
    public static final double COPPER_LOSS = 0.08;
    public static final double CORE_LOSS = 0.07;
    public static final double MIN_EFFICIENCY = 0.1;

    /**
     * 发电机、电动机的效率 = 1 − 铜损 × 绕组相对电阻 − 铁损 × 铁芯损耗系数（docs/017）。
     * 坩埚铜（相对电阻 7）绕的只有 37%，三分之二的电变成热；硅钢片铁芯把铁损减半，到 88.5%。
     */
    public static double machineEfficiency(double winding, double core) {
        return Math.max(MIN_EFFICIENCY, 1 - COPPER_LOSS * winding - CORE_LOSS * core);
    }

    private ElectricSources() {}
}
