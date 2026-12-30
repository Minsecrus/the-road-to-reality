package com.trtr.process;

import com.trtr.chem.Mixture;

/**
 * 堆场（docs/018）：散料堆的几何、受潮和自热。纯数值。
 *
 * <pre>
 * 一格 8 层，一层 32 件，满格 256 件。比旁边高出半格以上就往下淌。
 * 自热：料和它上面压着的料合计超过一格半（384 件），氧化的热散不出去，堆心慢慢升温。
 *       压得越厚越快（至多两倍），厚度降到一格半以下就慢慢凉。
 *            烟煤、洗煤、矸石 ×1    褐煤 ×2    黄铁矿 ×1.3（按 FeS₂ 的 mol 占比）    无烟煤、焦炭、木炭不自热
 *       ×1 时：10 分钟开始冒烟，20 分钟着火。水帮着黄铁矿氧化，受潮再快一半。
 * 着火后：一格煤每 4 秒烧掉一件，黄铁矿每 10 秒烧成一件氧化铁；热传给挨着的格子。
 * 受潮（淋雨或挨着水）：生石灰每秒消化两件；盐、纯碱这类每 10 秒冲走一件。
 * </pre>
 */
public final class StockpileRules {
    public static final int LAYERS = 8;
    public static final int PER_LAYER = 32;
    public static final int CAPACITY = LAYERS * PER_LAYER;
    /** 堆角：比邻格高出这么多件就淌过去一层。 */
    public static final int REPOSE = CAPACITY / 2;

    public static final int CRITICAL_DEPTH = CAPACITY * 3 / 2;
    public static final double MAX_DEPTH_FACTOR = 2;
    public static final int SECONDS_TO_FIRE = 1200;
    /** 热度 0～1：0.5 起冒烟，1 着火。 */
    public static final double SMOKING = 0.5;
    public static final double COOLING_PER_SECOND = 1.0 / 600;
    public static final double WET_FACTOR = 1.5;
    /** 紧挨着烧着的一格，每秒升这么多。 */
    public static final double SPREAD_PER_SECOND = 1.0 / 180;

    public static final double LIGNITE_ACTIVITY = 2;
    public static final double COAL_ACTIVITY = 1;
    public static final double PYRITE_ACTIVITY = 1.3;
    /** 黄铁矿占到这么多才算黄铁矿堆。 */
    public static final double PYRITE_SHARE = 0.4;

    public static final int COAL_BURN_SECONDS = 4;
    public static final int PYRITE_BURN_SECONDS = 10;
    public static final int SLAKED_PER_SECOND = 2;
    public static final int WASH_SECONDS = 10;

    public static int layers(int count) {
        return Math.max(1, Math.min(LAYERS, (count + PER_LAYER - 1) / PER_LAYER));
    }

    /** 每秒升的热度；depth 是这一格连同压在上面的件数，activity 是这一格的平均活性。 */
    public static double warming(double activity, int depth, boolean wet) {
        if (activity <= 0 || depth < CRITICAL_DEPTH) return -COOLING_PER_SECOND;
        double factor = Math.min(MAX_DEPTH_FACTOR, (double) depth / CRITICAL_DEPTH);
        return activity * factor * (wet ? WET_FACTOR : 1) / SECONDS_TO_FIRE;
    }

    public static double pyriteActivity(Mixture ore) {
        double total = ore.totalMoles();
        double share = total <= 0 ? 0 : ore.amountOf(DressingSubstances.PYRITE) / total;
        return share < PYRITE_SHARE ? 0 : PYRITE_ACTIVITY * share;
    }

    private StockpileRules() {}
}
