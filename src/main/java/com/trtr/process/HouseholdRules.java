package com.trtr.process;

/**
 * 过日子用掉什么。一件东西有人要，是因为旧的用完了、穿破了、打碎了：灯油点掉，衣服磨破，陶罐摔了，屋顶要补，天冷要烧火。
 * 自家的聚落和邻镇用同一份。纯数值。
 *
 * <p>一年按 96 天折：四季模组里一年就是这么长，没有装也按它算。
 */
public final class HouseholdRules {
    public static final double YEAR_DAYS = 96;
    /** 一户几口人。 */
    public static final double HOUSEHOLD = 5;

    /** 一项用度；units 是一个人一天用掉几件有代表性的东西（一支蜡烛、一匹布……）。口粮、盐、柴火和工具另有算法。 */
    public enum Need {
        /** 口粮，一天一份。 */
        FOOD(1),
        SALT(SettlerRules.SALT_PER_PERSON_DAY),
        /** 屋里的火；见 {@link #warmthMegajoules}。 */
        WARMTH(0),
        /** 一户四晚点掉一支蜡烛。 */
        LIGHT(1 / HOUSEHOLD / 4),
        /** 一身衣服四块布，穿一年。 */
        CLOTHING(4 / YEAR_DAYS),
        /** 做饭的陶罐一般用不过一两年：一户一年打碎五件（Foster 1960、David 1972 对陶工村的调查）。 */
        POTTERY(1 / YEAR_DAYS),
        /** 一间屋一百五十块料，一年换掉百分之三。 */
        REPAIR(150 * 0.03 / HOUSEHOLD / YEAR_DAYS),
        /** 一年病一场。 */
        MEDICINE(1 / YEAR_DAYS),
        /** 干活磨掉的工具，按做出来的价值折；见 {@link #TOOL_SHARE}。 */
        TOOLS(0);

        private final double units;

        Need(double units) {
            this.units = units;
        }

        public double units() {
            return units;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 做出一份价值的东西，磨掉这么多价值的工具（工业化以前的农具、矿具约占产值百分之几）。 */
    public static final double TOOL_SHARE = 0.05;

    /** 老式木屋一户散热约 200 W/K（一百平方米外墙屋顶，U 约 1.5，加上漏风），摊到每人。 */
    private static final double LOSS_W_PER_K = 200 / HOUSEHOLD;
    /** 屋里烧到 288 K 就算暖和。 */
    public static final double COMFORT_K = 288;
    /** 敞着的火塘只有一成半的热留在屋里。 */
    private static final double HEARTH = 0.15;

    /** 一个人一天要烧多少兆焦的柴，取决于外面多冷。 */
    public static double warmthMegajoules(double outdoorK) {
        return LOSS_W_PER_K * Math.max(0, COMFORT_K - outdoorK) * SettlerRules.SECONDS_PER_DAY / HEARTH / 1e6;
    }

    /** 屋里的暖气片散了 joules，顶得上烧多少兆焦的柴：暖气的热全留在屋里，火塘的热大半从烟囱走了。 */
    public static double firewoodSpared(double joules) {
        return Math.max(0, joules) / HEARTH / 1e6;
    }

    /** 余粮不到这么多天，仓库里的食物就不拿去集市上卖。 */
    public static final double FOOD_KEEP_DAYS = 5;
    /** 集市上有这么多类东西买得到，算货色齐全。 */
    public static final int GOOD_CHOICE = 4;
    /** 手里攒够这么多天的工钱，多出来的才舍得花在好吃的上，一天花掉多出来的十分之一。 */
    public static final double SAVINGS_DAYS = 5;
    public static final double TREAT_SHARE = 0.1;

    private HouseholdRules() {}
}
