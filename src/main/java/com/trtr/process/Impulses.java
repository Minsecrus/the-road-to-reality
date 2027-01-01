package com.trtr.process;

/**
 * 一通一断的触点怎样传一个数（docs/052）。纯数值，不依赖 Minecraft。
 *
 * <pre>
 * 时长  每 15 秒合一次，合多久就是读数：合 3 秒是刻度的起点，合 12 秒是满刻度
 * 计数  每过一份料合一下：合几下就是几份
 * </pre>
 *
 * 触点只有通和断，走得过电报线、继电器和无线电，走多远都不走样：1930 年代美国 Bristol 公司的 Metameter 就是这样隔着城市
 * 传水位和压力的，周期也是十五秒（商标 1934 年申请，接收机见美国专利 3404264）。代价是慢，十五秒才来一个数。
 *
 * <p>时长的起点不是零，断了线就一下也不来，看得出是线断。计数没有这个本事：没有脉冲，可能是没有料过，也可能是线断了。
 * 它的好处是总数不会被线的好坏带偏，少一下就是少一份。
 */
public final class Impulses {
    /** 时长制一个周期多少刻。 */
    public static final int CYCLE = 300;
    private static final double SHORTEST = 0.2, LONGEST = 0.8;
    /** 计数时触点合多久、两下之间至少松开多久，刻。 */
    public static final int PULSE = 4;
    /** 一个周期半没动静，就是断了。 */
    public static final int SILENT = CYCLE * 3 / 2;

    /** 占量程这么多（0～1），这一周期触点合多少刻。 */
    public static int closedTicks(double fraction) {
        return (int) Math.round(CYCLE * (SHORTEST + (LONGEST - SHORTEST) * Math.clamp(fraction, 0, 1)));
    }

    /** 合了这么多刻，占量程的几成；长短不像话（不是时长制的信号）返回 NaN。 */
    public static double fraction(long closedTicks) {
        double share = (double) closedTicks / CYCLE;
        if (share < SHORTEST - 0.02 || share > LONGEST + 0.02) return Double.NaN;
        return Math.clamp((share - SHORTEST) / (LONGEST - SHORTEST), 0, 1);
    }

    /**
     * 由最近几下脉冲隔了多久推出此刻的流量。下一下迟迟不来，流量就一点点往下掉，不会停在原来的数上。
     *
     * @param weight 一下算多少
     * @param gap    最近几下平均隔了多少刻；还没有两下是 0
     * @param since  离最近一下多少刻
     */
    public static double rate(double weight, long gap, long since) {
        return gap <= 0 ? 0 : 20 * weight / Math.max(gap, since);
    }

    private Impulses() {}
}
