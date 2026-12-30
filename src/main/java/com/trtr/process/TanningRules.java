package com.trtr.process;

/**
 * 制革的补全（docs/020 第四节）：浸灰、植鞣、明矾鞣。池子只存"开始的时刻"，取皮时再算（惰性求值）。
 */
public final class TanningRules {
    public static final int TICKS_PER_DAY = 24000;

    /** 池里的液体。 */
    public enum Liquor {
        NONE(0), WATER(0),
        /** 石灰浆：浸灰脱毛 3 个游戏日。 */
        LIME(3),
        /** 树皮液：植鞣 10 个游戏日。 */
        BARK(10),
        /** 明矾 + 盐：白鞣 1 个游戏日。 */
        ALUM(1),
        /** 铬盐：铬鞣 6 小时（四分之一个游戏日）。 */
        CHROME(0.25);

        private final double length;

        Liquor(double days) {
            this.length = days;
        }

        public int days() {
            return (int) Math.ceil(length);
        }

        public long ticks() {
            return Math.round(length * TICKS_PER_DAY);
        }
    }

    /** 皮的状态。 */
    public enum Hide { SCRAPED, LIMED, DELIMED, TANNED, TAWED }

    /** 这种皮能不能下这种池。清水池用来脱灰，不用等。 */
    public static boolean accepts(Liquor liquor, Hide hide) {
        return switch (liquor) {
            case LIME -> hide == Hide.SCRAPED;
            case WATER -> hide == Hide.LIMED;
            case BARK, ALUM, CHROME -> hide == Hide.DELIMED;
            case NONE -> false;
        };
    }

    public static boolean ready(Liquor liquor, long elapsedTicks) {
        return liquor != Liquor.NONE && elapsedTicks >= liquor.ticks();
    }

    /** 取出时得到的皮：时间不够原样取回。 */
    public static Hide result(Liquor liquor, Hide hide, long elapsedTicks) {
        if (!accepts(liquor, hide) || !ready(liquor, elapsedTicks)) {
            return hide;
        }
        return switch (liquor) {
            case LIME -> Hide.LIMED;
            case WATER -> Hide.DELIMED;
            case BARK, CHROME -> Hide.TANNED;
            case ALUM -> Hide.TAWED;
            case NONE -> hide;
        };
    }

    /** 鞣制革做的皮具寿命 ×3。 */
    public static final int TANNED_DURABILITY_FACTOR = 3;

    private TanningRules() {}
}
