package com.trtr.process;

/**
 * 模锻（docs/014 模锻）：烧红的钢条在一副刻好的钢模里挨几下重锤，流满型腔，挤出来的飞边切掉回炉。纯数值。
 * 一副模要四根好钢、上刨床刻，头一件贵得很；往后每件只要几秒，件件一样，不用看锻打的火候和手法。
 */
public final class DieForging {
    /** 刻一副模要几根钢条。 */
    public static final int DIE_BARS = 4;
    /** 飞边：合模线上一圈，占料的一成。真实的小件一到三成。 */
    public static final double FLASH = 0.1;
    /** 夹板锤的功率，W：半吨的锤头提一米半，两三秒落一次。 */
    public static final double WATTS = 3000;
    /** 太冷了流不动，只把模撑坏。 */
    public static final double MIN_K = 1200;
    /** 一根钢条的体积 cm³；填满型腔的应变、飞边的约束把热态屈服应力翻的倍数（锻造手册：闭式模 3～5 倍）。 */
    private static final double BAR_CM3 = 71, STRAIN = 1.5, CONSTRAINT = 3;

    /** 热钢的流动应力，MPa：1450 K 六十，每冷三百度翻两番多。 */
    private static double flowStress(double temperatureK) {
        return 60 * Math.exp((1450 - temperatureK) / 200);
    }

    /** 把 bars 根料锻满要多少焦。 */
    public static double joules(int bars, double temperatureK) {
        return bars * BAR_CM3 * flowStress(temperatureK) * STRAIN * CONSTRAINT;
    }

    /** 一副模磨到头的那么多点。 */
    public static final int DIE_LIFE = 10_000;

    /**
     * 锻一件磨掉模多少点：料越多、越冷磨得越快；模越硬磨得越慢，硬一级少磨一半（{@link Wear}）。没淬火的碳钢模锻几十件就塌角，
     * 淬硬的一两百件，合金钢淬硬的再翻番。真的锻模能锻几千上万件，照游戏里的用量压缩。
     */
    public static int wear(int bars, double temperatureK, double dieHardness) {
        return (int) Math.ceil(DIE_LIFE / 120.0 * Math.sqrt(bars) * Math.sqrt(flowStress(temperatureK) / 60) * Wear.pascals(5.5) / Wear.pascals(dieHardness));
    }

    /** 锤一件，模崩了的机会：淬完没回火的脆，几十件里就裂一副；回过火的不裂。 */
    public static double cracks(double toughness) {
        return 0.2 * Math.max(0, 0.5 - toughness);
    }

    private DieForging() {}
}
