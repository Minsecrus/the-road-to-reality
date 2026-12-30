package com.trtr.process;

/**
 * 触媒烧结（docs/017 催化剂）：床温远高过工作窗口时，细小的金属粒子长大、孔道塌掉，活性永远回不来。
 * 刚过界线每分钟掉 1%，每再高 50 K 快一倍。纯函数。
 */
public final class Sintering {
    /** 每种触媒开始烧结的床温 K。窗口上限：钒 900、铂 900、铁 800、变换 750。 */
    public static final double VANADIUM_K = 900;
    public static final double PLATINUM_K = 1000;
    public static final double IRON_K = 850;
    public static final double SHIFT_K = 800;
    public static final double LOSS_PER_MINUTE = 0.01;
    public static final double DOUBLING_K = 50;

    public static boolean sinters(double temperatureK, double limitK) {
        return temperatureK > limitK;
    }

    /** 在这个床温待一秒之后剩下的活性。 */
    public static double after(double activity, double temperatureK, double limitK) {
        if (!sinters(temperatureK, limitK)) return activity;
        return Math.max(0, activity - LOSS_PER_MINUTE / 60 * Math.pow(2, (temperatureK - limitK) / DOUBLING_K));
    }

    private Sintering() {}
}
