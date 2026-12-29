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
