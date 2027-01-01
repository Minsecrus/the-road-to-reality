package com.trtr.process;

/**
 * 电源的数值规则（docs/014 M4c 电源）：伏打电堆、丹尼尔电池、铅酸蓄电池。水轮机见 WaterScale。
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

    /** 这么多、这么浓的硫酸够不够灌一格。一只 250 mB 的陶罐装满，取整之后会差百分之几 mB，差不到 1 mB 的也算满。 */
    public static boolean fillsLeadAcid(double volumeMb, double acidFraction) {
        return acidFraction >= LEAD_ACID_MIN_ACID && volumeMb > LEAD_ACID_FILL_MB - 1;
    }
    /** 充电时每块蓄电池最多吃的功率，W。 */
    public static final double LEAD_ACID_CHARGE_WATTS = 2000;
    /**
     * 放电时一块蓄电池最多送得出多少，W。电流越大，内阻上压掉的越多，单格跌到 1.75 V 就不能再拖了（蓄电池的终止电压）。
     *
     * <pre>
     * 单格的电动势 = 酸的比重 + 0.84（蓄电池手册里的经验式：1.28 时 2.12 V，1.10 时 1.94 V）
     * 内阻 ≈ 0.1 ÷ 安时数，Ω（100 Ah 的单格约一毫欧）；放空时极板盖满硫酸铅，酸也稀了，涨到两倍
     * 最大功率 = 1.75 ×（电动势 − 1.75）÷ 内阻，满电时约合一小时把电放光三遍
     * </pre>
     *
     * 游戏里一天只有二十分钟，充电那 2000 W 折回真机正好是七小时率，所以放电也按同样的 72 倍算。
     */
    public static double leadAcidDischargeWatts(double charged) {
        double full = Math.clamp(charged, 0, 1);
        double ampereHours = LEAD_ACID_JOULES / LEAD_ACID_VOLTS / 3600;
        double ohms = 0.1 / ampereHours * (2 - full);
        return DAYS_FASTER * LEAD_ACID_END_VOLTS * (leadAcidDensity(full) + 0.84 - LEAD_ACID_END_VOLTS) / ohms;
    }

    private static final double LEAD_ACID_END_VOLTS = 1.75;
    /** 游戏里一天二十分钟，真的一天二十四小时。 */
    private static final double DAYS_FASTER = 72;
    /** 充到这么满，极板开始分解水冒气（单格 2.4 V 上下，约九成）。 */
    public static final double LEAD_ACID_GASSING = 0.9;
    /** 酸的比重，放空和充满时：比重计读它就知道还剩多少电。 */
    public static final double LEAD_ACID_FLAT_DENSITY = 1.10, LEAD_ACID_FULL_DENSITY = 1.28;

    /** 存了几成电时酸的比重，g/cm³。放电 Pb + PbO₂ + 2H₂SO₄ → 2PbSO₄ + 2H₂O，用掉的酸和放出的电成正比。 */
    public static double leadAcidDensity(double charged) {
        return LEAD_ACID_FLAT_DENSITY + (LEAD_ACID_FULL_DENSITY - LEAD_ACID_FLAT_DENSITY) * Math.clamp(charged, 0, 1);
    }

    // ---- dynamo and motor ratings

    /** 直流发电机最多吃的轴功率，W。 */
    public static final double DYNAMO_SHAFT_WATTS = 120_000;
    /** 电动机最多出的轴功率，W。 */
    public static final double MOTOR_SHAFT_WATTS = 10_000;

    private ElectricSources() {}
}
