package com.trtr.process;

import java.util.List;

/**
 * 管螺纹合不合（docs/014 螺纹）。纯数值。
 *
 * <p>拧进去十圈，每圈的螺距差一点，十圈就积成十倍：差得多了，前两圈还咬得上，往后顶死，拧不到底。从前每家作坊照自己那根丝杠车丝锥，
 * 各家的螺纹互不认得；惠特沃斯（1841）让大家都用同一个螺距，可是光说定还不行，丝杠要够匀，各家车出来的才真的一样。
 */
public final class Threads {
    /** 拧进十圈积下来差这么多微米以内，麻丝和铅油还塞得住。 */
    public static final int PACKING = 70;
    /** 记到十微米：再细，麻丝盖过去了。 */
    private static final int STEP = 10;

    /**
     * 照一根丝杠车出来的丝锥板牙，十圈积下来比标准多或少多少微米。同一根丝杠每次车出来都一样；
     * form 是丝杠的误差，which 认得是哪一根。
     */
    public static int cut(double form, long which) {
        double lean = 2 * new java.util.Random(which * 0x9E3779B97F4A7C15L).nextDouble() - 1;
        return (int) Math.round(form * lean / STEP) * STEP;
    }

    /** 拿现成的丝锥攻一副新的：螺距照抄，差不了几微米。luck 是标准正态分布里抽的一个数。 */
    public static int copied(int master, double luck) {
        return (int) Math.round((master + 4 * Math.clamp(luck, -2, 2)) / STEP) * STEP;
    }

    /** 两头的螺纹拧不拧得上。转接头两端各车一种，有一种对得上就行；没记的（法兰、承插口）和谁都接得上。 */
    public static boolean mate(List<Integer> one, List<Integer> other) {
        if (one.isEmpty() || other.isEmpty()) return true;
        for (int a : one) for (int b : other) if (Math.abs(a - b) <= PACKING) return true;
        return false;
    }

    /** 和标准的合得上：丝杠够匀的作坊车出来都是它。 */
    public static boolean standard(int lead) {
        return Math.abs(lead) <= PACKING / 2;
    }

    private Threads() {}
}
