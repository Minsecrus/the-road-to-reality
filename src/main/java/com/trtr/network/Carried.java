package com.trtr.network;

/**
 * 收下了、还没送出去的能量，焦耳。轴、线、铁芯另一侧各按自己的拍子每秒结算一次，先后差着一秒；
 * 这一秒多收的不能扔掉，留到下一秒先用，下一秒就少收这么多。真机器里它是转子的动能：发电机组存着两到九秒额定功率的转动惯量
 * （电力系统里的惯性常数 H），负荷忽然加减，先由它顶着，调速器随后才跟上。
 *
 * <p>因此轴上取走的功，不是送上了线，就是变成损耗的热，或者还在这里，三样相加分文不差。
 */
public final class Carried {
    /** 手里留着下一秒用量的一成：负荷忽然上来，头一拍不至于整网塌下去。留着的不算损耗。 */
    private static final double SPARE = 1.1;

    private double joules;

    public double joules() {
        return joules;
    }

    public void take(double joules) {
        this.joules += Math.max(0, joules);
    }

    /** 送出去这么多；不会多过手里有的。 */
    public void give(double joules) {
        this.joules = Math.max(0, this.joules - joules);
    }

    /** 转子停了。 */
    public void stop() {
        joules = 0;
    }

    public void restore(double joules) {
        this.joules = Math.max(0, joules);
    }

    /** 下一秒要送 wanted，这一秒还得收进来多少。idle 是空载也留着的那一点。 */
    public double lacking(double wanted, double idle) {
        return Math.max(0, Math.max(wanted * SPARE, idle) - joules);
    }
}
