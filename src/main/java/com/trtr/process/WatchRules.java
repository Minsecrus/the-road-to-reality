package com.trtr.process;

/**
 * 值班的规则（docs/021 值班）：几点换班、谁歇够了、多久打一次钟、钟和更鼓各管多大一片。
 * 纯数值，不依赖 Minecraft；接线在 com.trtr.settler.Watches。
 */
public final class WatchRules {
    /**
     * 一班十二小时，早晚六点换班：日夜不停的高炉、煤气厂、发电厂直到第一次世界大战后都是两班倒，美国钢铁业到 1923 年才改成三班。
     */
    public static final int SHIFT_TICKS = 12_000;
    /** 值班的每小时到钟前打一次。John Whitehurst 约 1750 年造的巡更钟就是这样看出守夜人睡没睡着的。 */
    public static final int ROUND_TICKS = 1000;
    /** 漏了这么多次就当没人值班。定出来的数：够从三百格方圆的一头走到钟前，也够绕一次路。 */
    public static final int MISSED_ROUNDS = 3;
    /**
     * 默认管钟所在区块四周各 9 个区块，共 19×19。定出来的数。每刻的用时相当于多一个模拟距离九到十的玩家，内存不止：
     * 边上的区块要跑实体，往外还有十三圈区块留在内存里（头一圈机器还转，实体不动；再往外都不转），合 45×45。这十三圈由等级定，
     * 换成每个区块各一张小票也一圈不少；要省内存只有调小这个半径。
     */
    public static final int DEFAULT_RADIUS = 9;
    /** 再大，加载票的等级就要小于零了。 */
    public static final int MAX_RADIUS = 31;
    /** 更鼓最远管四周各 5 个区块。定出来的数：装得下一个聚落和它旁边的早期作坊。 */
    public static final int DRUM_RADIUS = 5;

    /** 这是第几班：双数白班，单数夜班。 */
    public static long shift(long dayTime) {
        return Math.floorDiv(dayTime, (long) SHIFT_TICKS);
    }

    public static boolean night(long shift) {
        return Math.floorMod(shift, 2L) == 1;
    }

    /** 这一班几点下班。 */
    public static String ends(long shift) {
        return night(shift) ? "6:00" : "18:00";
    }

    /** 上一班站过的人这一班要睡觉。last 是他最近站过的一班。 */
    public static boolean rested(long last, long shift) {
        return last != shift - 1;
    }

    /**
     * 要让 radius 以内的区块都真的运转，票要多伸出去两圈：离票心 n 个区块的等级是 33 − 伸出去的圈数 + n，
     * 实体和方块实体都走的等级是 31。
     */
    public static int reach(int radius) {
        return radius + 2;
    }

    /** 方圆多少格。 */
    public static int blocks(int radius) {
        return 16 * (2 * radius + 1);
    }

    private WatchRules() {}
}
