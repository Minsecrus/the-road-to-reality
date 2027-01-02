package com.trtr.process;

/**
 * 反应堆控制台每秒替人做的决定：控制棒提多少、放多少，什么时候自动停堆。控制台和试算（{@link PileTrial}）都问它。
 */
public final class PileControl {
    /** 定值，W：从刚看得见到四台汽轮机。 */
    private static final double[] SETTINGS = {0, 1, 1_000, 50_000, 500_000, 900_000, 1_800_000, 2_700_000, 3_600_000, 5_000_000, 7_500_000};
    /** 升得比每 e 倍这么多秒还快就停堆；平时按这么多秒往上提。 */
    private static final double TRIP_PERIOD = 8, EASY_PERIOD = 30;
    /** 燃料热到离这里一百度，就开始按比例少要功率；到了这里一点也不要，K。 */
    private static final double EASE_K = 800;
    /** 没人指挥时控制棒自己每秒提起、放下全长的几成；FALL 是松了手往下掉。 */
    public static final double RAISE = 0.004, LOWER = 0.02, FALL = 0.5;

    public static int settings() {
        return SETTINGS.length;
    }

    public static double watts(int setting) {
        return SETTINGS[setting];
    }

    public static int clamp(int setting) {
        return Math.clamp(setting, 0, SETTINGS.length - 1);
    }

    /** 这一秒控制棒该动全长的几成，正的是提。target 是定好的功率，W；held 为假（停堆、控制台没电）就放手。 */
    public static double order(PileRules.Core core, double target, boolean held) {
        if (!held) return -FALL;
        if (target <= 0) return -0.01;
        // The load decides how much heat is wanted: as the coolant comes back hotter the regulator asks for less than the set power.
        double full = Math.max(1, target * Math.clamp((EASE_K - core.fuelK) / 100, 0, 1));
        // The regulator sees only what the counters show: below that it goes on pulling blind.
        double period = core.watts < PileRules.VISIBLE_WATTS ? Double.POSITIVE_INFINITY : core.period();
        if (core.watts > 1.05 * full) return -Math.min(0.01, 0.004 * (core.watts / full - 1));
        if (period < 15) return -0.004;
        return core.watts < 0.97 * full && period > EASY_PERIOD ? period > 200 ? 0.003 : 0.001 : 0;
    }

    /** 提起 withdrawn 的棒动了 change 以后。goal 是信号准它提到几成，0 是不准提：那就掉下去。 */
    public static double moved(double withdrawn, double change, double goal) {
        boolean permitted = goal > 0;
        return Math.max(0, Math.min(permitted ? goal : 1, withdrawn + (permitted ? change : -FALL)));
    }

    /** 该不该自动停堆，为什么；不该是空的。 */
    public static String trips(PileRules.Core core, double target) {
        if (core.watts < PileRules.VISIBLE_WATTS) return "";
        if (core.fuelK > PileRules.TRIP_K) return "hot";
        if (core.period() < TRIP_PERIOD) return "fast";
        return core.watts > 1.3 * Math.max(1000, target) && core.period() < 1000 ? "high" : "";
    }

    private PileControl() {}
}
