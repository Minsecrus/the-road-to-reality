package com.trtr.process;

import java.util.List;
import java.util.function.Predicate;

/**
 * 居民在集市上买什么（docs/021 聚落成长"30+：集市"）。口粮和盐由公共仓库按人发，这里是一家人另外添置的：
 * 吃得好一点的东西最常买，灯油蜡烛和衣服其次，碗罐、零用的盐、药再次，工具好几年才换一件。纯数值。
 */
public final class HouseholdRules {
    /** 一类想买的东西；reserve 是仓库里至少给工人留几件，不卖到精光。 */
    public enum Want {
        FOOD(0), LIGHT(0), CLOTHING(0), POTTERY(0), SALT(8), MEDICINE(2), TOOLS(2);

        private final int reserve;

        Want(int reserve) {
            this.reserve = reserve;
        }

        public int reserve() {
            return reserve;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 买东西的次序，轮着来：十二件里吃的四件，灯火、衣物各两件，陶器、盐、药、工具各一件。 */
    public static final List<Want> ROUND = List.of(Want.FOOD, Want.LIGHT, Want.CLOTHING, Want.FOOD, Want.POTTERY, Want.SALT,
            Want.FOOD, Want.CLOTHING, Want.LIGHT, Want.FOOD, Want.TOOLS, Want.MEDICINE);
    /** 余粮不到这么多天，仓库里的食物就不拿去集市上卖。 */
    public static final double FOOD_KEEP_DAYS = 5;
    /** 集市上有这么多类东西买得到，算货色齐全。 */
    public static final int GOOD_CHOICE = 4;

    /**
     * 这一次买哪一类：从第 turn 个起往后找第一类有货的。都没有返回 −1。
     *
     * @return {@link #ROUND} 里的下标
     */
    public static int next(int turn, Predicate<Want> stocked) {
        for (int step = 0; step < ROUND.size(); step++) {
            int at = Math.floorMod(turn + step, ROUND.size());
            if (stocked.test(ROUND.get(at))) return at;
        }
        return -1;
    }

    private HouseholdRules() {}
}
