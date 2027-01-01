package com.trtr.process;

import com.trtr.chem.Heat;

/**
 * 食物新鲜度（docs/020 第二节 保存表）。只存“制作日”，用到时再算（023 惰性求值）。
 * 纯规则：游戏日、温度进，坏没坏、还剩几天出。
 *
 * <p>制作日是折算过的：相当于哪一天做好、此后一直放在 {@link Heat#AMBIENT_K}。放得冷，日子过得慢，制作日就往后挪；
 * 放得热就往前挪（{@link #rate}）。冷库、冰箱、冰窖、雪地和丛林里的箱子只是温度不同。
 */
public final class Freshness {
    /** 保存方法及其保质期（游戏日）。 */
    public enum Kind {
        FRESH(3), COOKED(5), DRIED(30), SMOKED(60), SALTED(120),
        /** 陶罐封存（油封）。 */
        POTTED(200),
        /** 封在釉面开了片的缸里：油和空气从裂缝里走，只比盐腌的差一截。 */
        POTTED_LEAKY(60);

        private final int shelfLifeDays;

        Kind(int shelfLifeDays) {
            this.shelfLifeDays = shelfLifeDays;
        }

        public int shelfLifeDays() {
            return shelfLifeDays;
        }
    }

    /** 没有制作日记录的食物。 */
    public static final long UNSTAMPED = Long.MIN_VALUE;
    public static final int TICKS_PER_DAY = 24000;

    public static long day(long dayTimeTicks) {
        return Math.floorDiv(dayTimeTicks, (long) TICKS_PER_DAY);
    }

    /** 已存放的天数；时间被往回拨时按 0 算。没有记录的按刚做好算。 */
    public static long ageDays(long madeDay, long today) {
        return madeDay == UNSTAMPED ? 0 : Math.max(0, today - madeDay);
    }

    /** 超过保质期即腐坏：第 shelfLife 天当天还能吃，之后不行。 */
    public static boolean spoiled(Kind kind, long madeDay, long today) {
        return ageDays(madeDay, today) > kind.shelfLifeDays();
    }

    public static long daysLeft(Kind kind, long madeDay, long today) {
        return Math.max(0, kind.shelfLifeDays() - ageDays(madeDay, today));
    }

    // ---- 冷热

    /** 温度每低 10 K 微生物长得慢到几分之一：冷藏区间实测 2～3，取 3。 */
    private static final double Q10 = 3;
    /** −18 ℃ 以下微生物不再长，只剩氧化、脱水那些慢账，按这个温度封住。 */
    private static final double FROZEN_K = 255;
    /** 40 ℃ 上下长得最快，再热也不更快；到 60 ℃ 就长不动了，所以刚出炉、还在火上的不坏。 */
    private static final double HOTTEST_K = 313;
    private static final double HELD_HOT_K = 333;

    /** 这个温度下一天顶常温的几天。 */
    public static double rate(double temperatureK) {
        if (temperatureK >= HELD_HOT_K) return 0;
        return Math.pow(Q10, (Math.max(FROZEN_K, Math.min(HOTTEST_K, temperatureK)) - Heat.AMBIENT_K) / 10);
    }

    /** 温度从 fromK 匀着变到 toK 的这段时间里的平均快慢。两头一样就是那个温度的。 */
    public static double meanRate(double fromK, double toK) {
        double from = rate(fromK);
        double to = rate(toK);
        return Math.abs(from - to) < 1e-6 || from <= 0 || to <= 0 ? (from + to) / 2 : (to - from) / Math.log(to / from);
    }

    /** 经原料的手做出来的东西：料还好，从今天重新算；料已经坏了，做出来也是坏的。 */
    public static long madeFrom(Kind kind, boolean spoiledInput, long today) {
        return spoiledInput ? today - kind.shelfLifeDays() - 1 : today;
    }

    /** 整个晾制过程下方一直有闷烧的篝火才算烟熏。 */
    public static Kind rackResult(boolean smokedThroughout) {
        return smokedThroughout ? Kind.SMOKED : Kind.DRIED;
    }

    private Freshness() {}
}
