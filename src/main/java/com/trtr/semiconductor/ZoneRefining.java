package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

/**
 * 区域熔炼（Pfann 1952）：一小段熔区从头走到尾。熔区前沿吃进固体，后沿凝出来的只带走 k 份，
 * 剩下的跟着熔区走，最后冻在尾巴上。一遍赶一点，走十来遍就干净了，把尾巴锯掉。
 */
public final class ZoneRefining {
    /** 熔区占几段。 */
    public static final int ZONE = 2;
    /** 走三档速度，cm/h；慢的分得干净，也长得出大晶粒。 */
    public static final double[] SPEEDS = {5, 15, 45};
    /** 熔区走过一段要多少秒。真实里一遍要一两个小时；快慢的比例照旧，时间压缩了。 */
    private static final double SECONDS_AT_SLOWEST = 6;
    /** 熔体里贴着界面、搅不动的那一层厚度 ÷ 扩散系数，s/cm：0.05 cm ÷ 1e-4 cm²/s。 */
    private static final double FILM = 500;

    public static double secondsPerCell(int speed) {
        return SECONDS_AT_SLOWEST * SPEEDS[0] / SPEEDS[speed];
    }

    /**
     * 有效分凝系数（Burton, Prim, Slichter 1953）：走得快，被推开的杂质来不及散进熔体，堆在界面前又被冻进去，k 趋近 1。
     *
     * @param cmPerSecond 凝固的速度
     */
    public static double effective(double k, double cmPerSecond, double film) {
        return k / (k + (1 - k) * Math.exp(-cmPerSecond * film));
    }

    /** 走完一遍以后的整根棒。added 是放在头上、第一口就化进熔区的掺杂剂，按每段的浓度计，下标是 {@link Dopant} 的序号。 */
    public static Crystal pass(Crystal bar, int speed, double[] added) {
        int length = bar.length();
        double v = SPEEDS[speed] / 3600;
        double[][] out = new double[length][Dopant.values().length];
        for (Dopant dopant : Dopant.values()) {
            double k = effective(dopant.segregation(bar.material()), v, FILM);
            double[] before = new double[length];
            for (int i = 0; i < length; i++) before[i] = bar.cells().get(i).of(dopant);
            double[] after = pass(before, k, Math.min(ZONE, length), added[dopant.ordinal()]);
            for (int i = 0; i < length; i++) out[i][dopant.ordinal()] = after[i];
        }
        List<Trace> cells = new ArrayList<>();
        for (double[] cell : out) cells.add(Trace.of(cell));
        // A slow zone lets the few best-placed grains swallow their neighbours.
        double before = bar.single() ? Crystal.POLY : bar.dislocations(); // melted through without a seed, a single crystal is one no longer
        double grains = speed == 0 ? Math.max(Crystal.COARSE, before / 5) : before;
        return new Crystal(bar.material(), cells, false, grains, false);
    }

    /** 一种杂质走一遍：zone 段一直化着，每凝一段就在前面化开一段；熔区到了头，最后几段从后往前一路冻完。 */
    static double[] pass(double[] solid, double k, int zone, double added) {
        int n = solid.length;
        double[] out = new double[n];
        double melt = added;
        for (int i = 0; i < zone; i++) melt += solid[i];
        double size = zone;
        for (int i = 0; i < n; i++) {
            // Freeze one cell in small steps: with k over 1 or under it the melt changes as the cell sets.
            int steps = 20;
            for (int s = 0; s < steps; s++) {
                double share = Math.min(melt, k * melt / size / steps);
                if (i + zone >= n && i == n - 1 && s == steps - 1) share = melt;
                out[i] += share;
                melt -= share;
                if (i + zone < n) melt += solid[i + zone] / steps;
                else size = Math.max(1.0 / steps, size - 1.0 / steps);
            }
        }
        return out;
    }

    private ZoneRefining() {}
}
