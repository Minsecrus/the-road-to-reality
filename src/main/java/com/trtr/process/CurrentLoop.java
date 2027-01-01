package com.trtr.process;

/**
 * 仪表线上的电流信号（docs/052）：4 mA 是刻度的起点，20 mA 是满刻度。纯数值，不依赖 Minecraft。
 *
 * <p>起点不是零，所以线上没有电流只有一个意思：线断了，或者那一头的表死了。读到 0 度和读不到，从此分得开；
 * 二十世纪三十年代的气动仪表用 3～15 psi，五十年代的电动仪表用 4～20 mA，都是为了这一条。
 *
 * <p>电流在一个圈里处处相等，线长一点、接头锈一点，送的数都不变，直到电源的 24 伏推不动为止。
 * 一圈里能串几台表、线能拉多远，由 {@link #reaches} 这条欧姆定律定，不另设上限。
 */
public final class CurrentLoop {
    public static final double ZERO_MA = 4, FULL_MA = 20;
    /** 量程两头各留一点余地，顶到头也还是好信号（NAMUR NE 43：3.8～20.5 mA）。 */
    public static final double LOWEST_MA = 3.8, HIGHEST_MA = 20.5;
    /** 低于 3.6 mA、高于 21 mA 不是读数，是毛病（NAMUR NE 43）。 */
    public static final double DEAD_MA = 3.6, FAULT_MA = 21;
    /** 测头坏了的变送器自己把电流顶到这里，让对面的表看得出来。 */
    public static final double BROKEN_ELEMENT_MA = 21.6;

    /** 变送器好好的，可是那里什么也没有可量的：线上有电流，又不是读数。 */
    public static final double NOTHING_MA = 3.5;

    /** 收信号的那一台供的电压，V。 */
    public static final double SUPPLY_VOLTS = 24;
    /** 两线制变送器自己要留下的电压，V：少于它就推不动里面的放大器。 */
    public static final double SENDER_VOLTS = 12;
    /** 每台收信号的表串一只 250 欧的电阻，4～20 mA 落成 1～5 V。 */
    public static final double RECEIVER_OHMS = 250;
    /** 触点发讯器里的限流电阻：合上时约 19 mA，不会把表冲坏。 */
    public static final double CONTACT_OHMS = 1000;
    /** 一格仪表线的电阻，Ω：去一根回一根，各 0.5 mm² 的铜芯，一格算一米（1.68 μΩ·cm）。 */
    public static final double WIRE_OHMS = 2 * 0.0168 / 0.5;

    /** 占量程这么多（0～1），该送多少毫安。 */
    public static double milliamps(double fraction) {
        return Math.clamp(ZERO_MA + (FULL_MA - ZERO_MA) * fraction, LOWEST_MA, HIGHEST_MA);
    }

    /** 这么多毫安占量程的几成；两头略微出格的按刻度头尾算。 */
    public static double fraction(double milliamps) {
        return Math.clamp((milliamps - ZERO_MA) / (FULL_MA - ZERO_MA), 0, 1);
    }

    /** 这是一个读数，还是线断、表坏、线短路。 */
    public static boolean reads(double milliamps) {
        return milliamps > DEAD_MA && milliamps < FAULT_MA;
    }

    /** 电源推得动多少毫安：圈里的电阻太大，大电流就上不去，读数顶在半截。 */
    public static double reaches(double wanted, double volts, double kept, double ohms) {
        return Math.min(wanted, 1000 * Math.max(0, volts - kept) / Math.max(1, ohms));
    }

    private CurrentLoop() {}
}
