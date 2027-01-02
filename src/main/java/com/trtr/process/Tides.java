package com.trtr.process;

/**
 * 潮（docs/058 潮汐）。纯数值，不依赖 Minecraft。一天两涨两落，每天晚五十分钟；月亮圆的和没有的时候是大潮，半圆的时候是小潮。
 * 原版的海面不动，所以平常的潮只改水头和咸淡，画不出来；大潮撞上风暴才真的漫上低处。
 */
public final class Tides {
    /** 从一次高潮到下一次，游戏刻：12 小时 25 分。 */
    public static final double PERIOD_TICKS = 24_000 * 12.42 / 24;
    /** 原版的月亮八天一圈。 */
    private static final double MOON_DAYS = 8;
    /** 潮位离平均海面最远多少格：大潮两格，小潮一格。世界各地从几乎没有到八米；取建得起潮汐磨坊的海岸那样的。为玩法选的数。 */
    private static final double MEAN = 1.5, SWING = 0.5;

    /** 这一天的高潮比平均海面高几格。dayTime 是世界的时间，第 0 天满月。 */
    public static double high(long dayTime) {
        return MEAN + SWING * Math.cos(4 * Math.PI * (dayTime / 24_000.0) / MOON_DAYS);
    }

    /** 此刻的潮位比平均海面高几格。 */
    public static double level(long dayTime) {
        return high(dayTime) * Math.cos(2 * Math.PI * dayTime / PERIOD_TICKS);
    }

    /** 正在涨。 */
    public static boolean rising(long dayTime) {
        return level(dayTime + 20) > level(dayTime);
    }

    /** 离下一次高潮还有多少刻。 */
    public static long untilHigh(long dayTime) {
        return (long) Math.ceil(PERIOD_TICKS - Math.floorMod(dayTime, (long) PERIOD_TICKS));
    }

    /** 风暴把海水推上岸，多高几格：平常的雨不算，下透了的雷暴一格出头（温带气旋的风暴潮常见一两米）。wet 是岸上这会儿有多湿。 */
    public static double surge(double wet) {
        return 1.5 * Math.max(0, wet - 0.9);
    }

    /** 海岸比平均海面高这么多：天然的滩岸就是大潮堆起来的，大潮自己漫不上去。 */
    public static final double SHORE = 2.1;

    /**
     * 河口的水有几成是海水。rise 是这一段河面比平均海面高几格：潮位比它高，海水才顶得上来，顶得越高掺得越多；
     * 河水大的时候把它推出去，枯水的时候它走得更远。
     */
    public static double salt(double level, double high, double rise, double times) {
        if (level <= rise || high <= 0) return 0;
        double reached = (level - rise) / high;
        return Math.clamp(reached * reached / Math.max(0.5, 2 * times), 0, 1);
    }

    private Tides() {}
}
