package com.trtr.process;

/**
 * 食物新鲜度（docs/020 第二节 保存表）。只存"制作日"，用到时再算（023 惰性求值）。
 * 纯规则：游戏日进，是否腐坏、还剩几天出。
 */
public final class Freshness {
    /** 保存方法及其保质期（游戏日）。 */
    public enum Kind {
        FRESH(3), COOKED(5), DRIED(30), SMOKED(60), SALTED(120),
        /** 陶罐封存（油封）。 */
        POTTED(200);

        private final int shelfLifeDays;

        Kind(int shelfLifeDays) {
            this.shelfLifeDays = shelfLifeDays;
        }

        public int shelfLifeDays() {
            return shelfLifeDays;
        }
    }

    /** 没有制作日记录的食物。 */
    public static final long UNSTAMPED = -1;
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

    /**
     * 晾架上的一步（风干、烟熏共用）：下雨淋着或泡在水里时不前进。
     * 阶段 0 空，1、2 晾着，3 晾好。
     */
    public static int rackStep(int stage, boolean rainedOn, boolean submerged) {
        if (stage <= 0 || stage >= 3 || rainedOn || submerged) {
            return stage;
        }
        return stage + 1;
    }

    /** 整个晾制过程下方一直有闷烧的篝火才算烟熏。 */
    public static Kind rackResult(boolean smokedThroughout) {
        return smokedThroughout ? Kind.SMOKED : Kind.DRIED;
    }

    private Freshness() {}
}
