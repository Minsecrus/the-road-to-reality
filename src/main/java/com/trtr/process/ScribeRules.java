package com.trtr.process;

/**
 * 抄书人的数（docs/048）：一本书要多少书架、多少纸墨、几天抄完。纯数值，接线在 com.trtr.settler。
 *
 * <p>附魔有多深，取原版附魔台自己的尺度：附魔定义里的最低花费 minCost（锋利 I 是 1，V 是 45，时运 III 是 33），
 * 别的模组的附魔也有这个数，不用另写表。
 */
public final class ScribeRules {
    /** 十五架书到顶，和原版附魔台一样。 */
    public static final int FULL_LIBRARY = 15;
    /** 书架在讲台四周几格以内算数；高低从讲台下一格到上两格。 */
    public static final int REACH = 4;
    public static final int REACH_DOWN = 1;
    public static final int REACH_UP = 2;
    /** 讲台上最多排几本。 */
    public static final int MAX_ORDERS = 8;

    /** 写一页要的刻数（玩家的手速，工人按效率折算），以及一个工作日写几页：一万刻伏案，剩下的走路、取料。这两个数为玩法而定。 */
    public static final int PAGE_TICKS = 200;
    public static final int PAGES_PER_DAY = 50;
    /**
     * 只有一架书时抄一本的工作日 = 2 + minCost ÷ 10：锋利 I 两天，经验修补四天半，锋利 V 六天半。为玩法而定：
     * 真的抄一部书要几个月，这里要让人觉得慢，又等得到。
     */
    public static final double BASE_DAYS = 2;
    public static final double DAYS_PER_COST = 0.1;
    /** 每一级三张纸（原版一本书的用纸）、一锭墨，整本一张皮做封面。 */
    public static final int SHEETS_PER_LEVEL = 3;
    public static final int INK_PER_LEVEL = 1;
    public static final int BINDING = 1;
    /** 一个工作日的工时，定价用（和 {@link Economy#WAGE_PER_HOUR} 说的是同一天）。 */
    public static final double HOURS_PER_DAY = 8;

    /** 抄得出这个深度要几架书。原版一架书顶两级，附魔台给到三十级为止，再深的也只要十五架。 */
    public static int shelves(int minCost) {
        return Math.clamp((minCost + 1) / 2, 1, FULL_LIBRARY);
    }

    /** 这些书架够抄到第几级；一级都不够是 0。costs[i] 是第 i + 1 级的 minCost。 */
    public static int highestLevel(int shelves, int[] costs) {
        int level = 0;
        while (level < costs.length && shelves >= shelves(costs[level])) level++;
        return level;
    }

    public static double days(int minCost) {
        return BASE_DAYS + DAYS_PER_COST * Math.max(0, minCost);
    }

    public static double pages(int minCost) {
        return PAGES_PER_DAY * days(minCost);
    }

    /** 查得到的书越多写得越快：十五架是没有书时的两倍。 */
    public static double speed(int shelves) {
        return 1 + Math.min(Math.max(0, shelves), FULL_LIBRARY) / (double) FULL_LIBRARY;
    }

    /** 还剩 pages 页，这样的书架、这样的工人，还要几天。 */
    public static double daysLeft(double pages, int shelves, double output) {
        return output <= 0 ? Double.POSITIVE_INFINITY : Math.max(0, pages) / (PAGES_PER_DAY * speed(shelves) * output);
    }

    private ScribeRules() {}
}
