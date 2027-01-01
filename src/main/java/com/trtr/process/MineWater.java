package com.trtr.process;

/**
 * 井下渗水的规则（docs/019「排水」）：低于地下水位的采空区，每个暴露的含水岩面每分钟渗出一点水，汇到最低处。
 */
public final class MineWater {
    /** 靠近水体、含水层这么多格以内也算在地下水位以下。 */
    public static final int NEAR_WATER = 12;
    /** 每个含水岩面每分钟的渗水量，mB（水位下 0 格处）。 */
    public static final double SEEP_MB_PER_FACE_MINUTE = 10;
    /** 每深 16 格渗水量加一倍。 */
    public static final int DEPTH_DOUBLING = 16;
    /** 一处矿井每分钟最多渗这么多（限速）。 */
    public static final double MAX_INFLOW_MB_PER_MINUTE = 4000;
    public static final int BUCKET_MB = 1000;

    // —— 含水层（019 排水：靠近含水层也渗水） ——
    /** 含水层（砂岩、砾岩、溶蚀的石灰岩、砂砾）的岩面渗水是普通裂隙岩的三倍；隔水层（页岩、板岩、黏土）只有四分之一。 */
    public static final double AQUIFER_FACTOR = 3.0;
    public static final double AQUITARD_FACTOR = 0.25;
    /** 含水层里的水面比海平面高这么多格（毛细带、上层滞水）。 */
    public static final int AQUIFER_HEAD = 12;

    /** 挨着含水层岩面的格子：比海平面高出不到 {@link #AQUIFER_HEAD} 格就渗水。 */
    public static boolean inAquifer(int y, int seaLevel, boolean touchesAquiferRock) {
        return touchesAquiferRock && y < seaLevel + AQUIFER_HEAD;
    }

    /** 按透水性折算过的岩面数的渗水量。 */
    public static double seepPerMinute(double weightedFaces, int depth) {
        if (weightedFaces <= 0) return 0;
        return weightedFaces * SEEP_MB_PER_FACE_MINUTE * (1 + Math.max(0, depth) / (double) DEPTH_DOUBLING);
    }

    // —— 螺旋泵、活塞泵组、斜井绞车、压缩空气、溶采与弗拉施法 ——
    /** 阿基米德螺旋：每级 8 格，一台只管一级。 */
    public static final int SCREW_STAGE_BLOCKS = 8;
    /** 活塞泵组：泵杆一路接下去，多级接力，最深这么多格；每秒的水量是链泵的两倍。 */
    public static final int PISTON_MAX_DEPTH = 128;
    public static final double PISTON_MB_PER_SECOND = 200;

    /** 活塞泵组的功率：每 8 格扬程、每秒 100 mB 200 W（018 负载表）。 */
    public static double pistonWatts(int head) {
        return MechanicalPower.pump(head) * PISTON_MB_PER_SECOND / MechanicalPower.PUMP_MB_PER_SECOND;
    }

    /**
     * 缸不圆 form 微米，提 head 格高的水还剩几成没从活塞边上漏回去。水压把皮碗撑开贴在缸壁上，跟得上一毫米；
     * 再宽的缝，水照 √(2gh) 冲下去（缝口收缩，打六折）。
     */
    public static double pistonKept(double form, int head) {
        return Fits.kept(form, 1000, 0.6 * 1000 * Math.sqrt(2 * 9.81 * Math.max(1, head)), PISTON_MB_PER_SECOND / 1000);
    }

    /** 斜井绞车一次拉一辆车，最远这么多格；功率同提升机（每 10 格高差 300 W）。 */
    public static final int INCLINE_REACH = 32;
    /** 斜井绞车的绳速，m/s：早年的矿山斜坡每秒一两米，绳鼓半径三十厘米、每分钟三十转正是这个数。 */
    public static final double INCLINE_SPEED = 1;
    /** 绳鼓、天轮和绳子自己吃掉两成。 */
    public static final double DRUM_EFFICIENCY = 0.8;
    /** 车轮在木轨、铁轨上滚的阻力，占重量的百分之二。 */
    private static final double ROLLING = 0.02;

    /** 绳子拉着 kg 重的车要多大劲，N；斜坡是四十五度的。 */
    public static double ropePull(double kg, boolean slope) {
        return kg * 9.81 * (slope ? Math.sqrt(0.5) * (1 + ROLLING) : ROLLING);
    }

    /** 空压机：4 kW 每秒压 0.5 mol（约 7 atm，8 kJ/mol）；一只储气罐 200 mol（018 钢瓶）。 */
    public static final double AIR_COMPRESSOR_WATTS = 4000;
    public static final double AIR_MOL_PER_SECOND = 0.5;
    /**
     * 缸不圆 form 微米，压进罐里的气还剩几成。铁环跟得上零点一毫米；八个大气压的空气从缝里漏，每平方米每秒约 66 kmol，
     * 一圈里只有压到头的那十分之一时间顶着这么高的压力。
     */
    public static double compressorKept(double form) {
        return Fits.kept(form, 100, 66_000 * 0.1, AIR_MOL_PER_SECOND);
    }

    public static final double AIR_RECEIVER_MOL = 200;
    /** 风钻的风管够得着的距离。 */
    public static final int AIR_HOSE_BLOCKS = 16;

    /** 钻井：每 5 秒进一格，300 W，最深 64 格。 */
    public static final double WELL_SINK_WATTS = 300;
    public static final double WELL_SINK_SECONDS = 5;
    public static final int WELL_MAX_DEPTH = 64;
    /** 手打冲击钻：五下进一格。 */
    public static final double HAND_BORE_PER_STRIKE = 0.2;
    /** 手打和机打一格费一样多的功，摊到一下上。 */
    public static final double HAND_BORE_JOULES = WELL_SINK_WATTS * WELL_SINK_SECONDS * HAND_BORE_PER_STRIKE;
    /** 溶采：常温饱和卤水每桶水溶 6.16 mol NaCl（36 g/100 g）；一块岩盐 28 mol；每秒注 100 mB。 */
    public static final double BRINE_MOL_PER_BUCKET = 6.16;
    public static final double SALT_MOL_PER_BLOCK = 28;
    public static final double WELL_WATER_MB_PER_SECOND = 100;
    public static final double WELL_TANK_MB = 4000;
    /** 弗拉施法：每 mol 硫要 400 mB 过热水（每吨硫十来吨水）和 0.5 mol 压缩空气；锅炉表压不低于 3 atm；一块自然硫 10 mol；满产每秒 1.25 mol。 */
    public static final double FRASCH_WATER_MB_PER_MOL = 400;
    public static final double FRASCH_AIR_PER_MOL = 0.5;
    public static final double FRASCH_GAUGE_ATM = 3;
    public static final double SULFUR_MOL_PER_BLOCK = 10;
    public static final double FRASCH_MOL_PER_SECOND = 1.25;
    public static final double SULFUR_ITEM_MOL = 5;

    public static boolean belowWaterTable(int y, int seaLevel, boolean waterNearby) {
        return y < seaLevel || waterNearby;
    }

    /** 一格采空区每分钟的渗水量，mB。depth 是水位以下的格数（水位以上但挨着水体的按 0）。 */
    public static double seepPerMinute(int rockFaces, int depth) {
        if (rockFaces <= 0) return 0;
        return rockFaces * SEEP_MB_PER_FACE_MINUTE * (1 + Math.max(0, depth) / (double) DEPTH_DOUBLING);
    }

    public static double limited(double inflowPerMinute) {
        return Math.min(MAX_INFLOW_MB_PER_MINUTE, Math.max(0, inflowPerMinute));
    }

    /** 水要不要往外排：出水口（平硐口）不高于这一格，水自己流走。 */
    public static boolean drains(int cellY, int outletY) {
        return outletY <= cellY;
    }

    /** 把每分钟 inflow mB 的水提 head 格所需的功率，W（按链泵：满速每秒 100 mB，每 8 格 200 W）。 */
    public static double pumpWatts(double inflowPerMinute, int head) {
        if (inflowPerMinute <= 0 || head <= 0) return 0;
        return inflowPerMinute / 60 / MechanicalPower.PUMP_MB_PER_SECOND * MechanicalPower.pump(head);
    }

    private MineWater() {}
}
