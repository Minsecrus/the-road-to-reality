package com.trtr.process;

/**
 * 水的尺度，只在这里换算（docs/058）。纯数值，不依赖 Minecraft。
 *
 * <p>开阔的水一格是一立方米，容器按毫桶，一格水正好是一桶：{@link #BLOCK_MB}。
 * 一个游戏日二十分钟，当现实的一天，所以水的一游戏秒顶现实的 {@link #DAY_COMPRESSION} 秒；
 * 瓦特不跟着压缩（ADR-010），水力的功率按现实的流量算，一秒用掉的水却是 72 秒的份。
 * 化学和冷热仍按 1 mB = 1 mL 算：同一桶水在釜里、在河里浓度一样，热容也一样。
 */
public final class WaterScale {
    /** 一格开阔的水，也是一桶。 */
    public static final double BLOCK_MB = 1000;
    /** 现实一天 86400 秒，游戏一天 1200 秒。 */
    public static final double DAY_COMPRESSION = 86_400 / 1200.0;
    /** 水的密度乘重力加速度，N/m³。 */
    public static final double WEIGHT = 1000 * 9.81;
    /** 水的比热，J/(mB·K)。 */
    public static final double HEAT_J_PER_MB_K = 4.184;

    /** 现实的流量 m³/s → 每游戏秒多少毫桶。 */
    public static double mbPerSecond(double cubicMetresPerSecond) {
        return cubicMetresPerSecond * DAY_COMPRESSION * BLOCK_MB;
    }

    /** 每游戏秒多少毫桶 → 现实的流量 m³/s。 */
    public static double cubicMetresPerSecond(double mbPerSecond) {
        return mbPerSecond / BLOCK_MB / DAY_COMPRESSION;
    }

    /**
     * 流量计上的升每秒：看得见的一秒里过去多少，一千毫桶一升，和桶、缸、管子上写的同一把尺。井、河、管子、阀、水轮机都按它报，
     * 一处的读数才比得过另一处。它不是现实的升每秒，乘压力不等于瓦特，那个由 {@link #watts} 换算。
     */
    public static double litresPerSecond(double mbPerSecond) {
        return mbPerSecond / 1000;
    }

    /** 每游戏秒 mbPerSecond 的水落下（或提起）headBlocks 格，水本身给出（或得到）多少瓦。 */
    public static double watts(double mbPerSecond, double headBlocks) {
        return WEIGHT * cubicMetresPerSecond(mbPerSecond) * headBlocks;
    }

    // —— 水轮、水轮机（效率取各自的实测范围，见 docs/058）——

    /** 上击水轮：水斗里的水靠重量压下去，Smeaton 1759 的模型和现代复测都在八成到九成。 */
    public static final double OVERSHOT_EFFICIENCY = 0.85;
    /** 下击水轮：只吃流速，理论上限 16/27 到一半，木桨实测三成上下。 */
    public static final double UNDERSHOT_EFFICIENCY = 0.33;
    /** 混流式水轮机在额定点附近。 */
    public static final double TURBINE_EFFICIENCY = 0.88;
    /**
     * 同一台机器倒过来当水泵。一上一下两样相乘是七成七：现实的抽水蓄能电站连电机、水道一起来回七成到八成
     * （美国能源信息署 2021 年全国平均 79%），水和机器这一半就是这么多；电动机、发电机的损失归电那边另算。
     */
    public static final double TURBINE_PUMPING = 0.88;

    /**
     * 一格宽的上击水轮接得下多少水，m³/s。净宽 0.6 m（扣掉轮毂和挡板），斗深 0.25 m，装到三成，轮缘线速度 1 m/s：
     * 接满时每格落差约 400 W。水再多从斗边溢出去。
     */
    public static final double OVERSHOT_INTAKE = 0.6 * 0.25 * 0.32 * 1.0;
    /** 下击水轮浸在水里的桨面，m²：一格宽，轮子比一格大，吃水两米。 */
    public static final double UNDERSHOT_PADDLE = 2.0;
    /** 水轮机的单位流量 m³/s：转轮 0.6 m，Q11 取 1.0（中低水头的混流式 0.9～1.2）。过流量 = 它 × √水头，4 格水头约 25 kW，16 格约 200 kW。 */
    public static final double TURBINE_UNIT_FLOW = 0.6 * 0.6 * 1.0;

    public static double overshotIntakeMb() {
        return mbPerSecond(OVERSHOT_INTAKE);
    }

    public static double overshotWatts(double mbPerSecond, double headBlocks) {
        return headBlocks <= 0 ? 0 : OVERSHOT_EFFICIENCY * watts(mbPerSecond, headBlocks);
    }

    /** 水轮机在这个水头下全开过多少水。 */
    public static double turbineIntakeMb(double headBlocks) {
        return headBlocks <= 0 ? 0 : mbPerSecond(TURBINE_UNIT_FLOW * Math.sqrt(headBlocks));
    }

    public static double turbineWatts(double mbPerSecond, double headBlocks) {
        return headBlocks <= 0 ? 0 : TURBINE_EFFICIENCY * watts(mbPerSecond, headBlocks);
    }

    /** 流速 v 的水相当于多高的落差，格：v²/2g。下击水轮的“落差”就是它。 */
    public static double velocityHead(double metresPerSecond) {
        return metresPerSecond * metresPerSecond / (2 * 9.81);
    }

    /** 这样的流速下，一只下击水轮的桨面扫过多少水。 */
    public static double undershotIntakeMb(double metresPerSecond) {
        return mbPerSecond(UNDERSHOT_PADDLE * Math.max(0, metresPerSecond));
    }

    public static double undershotWatts(double mbPerSecond, double metresPerSecond) {
        return UNDERSHOT_EFFICIENCY * watts(mbPerSecond, velocityHead(metresPerSecond));
    }

    /**
     * 河水的流速，m/s。沿一条河往下游，流速只随平均流量的 0.1 次方涨；同一处涨水时随流量的 0.34 次方涨
     * （Leopold、Maddock 1953 的水力几何）。mean 是这一段的常年平均流量，now 是眼下的。
     */
    public static double speed(double meanMb, double nowMb) {
        if (meanMb <= 0 || nowMb <= 0) return 0;
        double mean = cubicMetresPerSecond(meanMb);
        return 1.1 * Math.pow(mean / 10, 0.1) * Math.pow(nowMb / meanMb, 0.34);
    }

    // —— 泵 ——

    /** 老式链泵、活塞泵把水提起来，轴上的功变成水的功大约一半：{@link MechanicalPower#pump} 折算出来的效率。 */
    public static double pumpEfficiency(double mbPerSecond, int headBlocks, double shaftWatts) {
        return shaftWatts <= 0 ? 0 : watts(mbPerSecond, headBlocks) / shaftWatts;
    }

    // —— 冷热 ——

    /** 水的汽化热，J/mB：由物质表里水的摩尔汽化热折过来，锅炉、蒸锅、甑、水套和池塘都用它。 */
    public static final double LATENT_J_PER_MB = com.trtr.chem.TRTRSubstances.WATER.vaporisationJoules() / com.trtr.chem.Solution.WATER_MOLAR_MASS;

    /** milliBuckets 的水收下 joules 以后升高几度。 */
    public static double warming(double joules, double milliBuckets) {
        return milliBuckets <= 0 ? 0 : joules / (HEAT_J_PER_MB_K * milliBuckets);
    }

    /** 水面向空气散热，W/(m²·K)：自然通风的池塘，蒸发、辐射和对流合计二十到四十。 */
    public static final double SURFACE_W_PER_M2_K = 30;

    private WaterScale() {}
}
