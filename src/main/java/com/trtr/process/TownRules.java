package com.trtr.process;

/** 一座镇子过日子离不开的几样，断了会怎样（docs/021 过日子）。纯数值。 */
public final class TownRules {
    /**
     * 一个人一天的用水，毫桶（一毫桶一升，{@link WaterScale}）。水在几百步以内、要自己提的人家，一人一天二十升上下，只够喝和做饭；
     * 少于这个数就顾不上洗（WHO 2003，Howard、Bartram）。
     */
    public static final double WATER_MB = 20;
    /** 一只桶打满要多少刻。 */
    public static final int FILL_TICKS = 30;
    /** 有水源、却一连几天一滴也打不上来，人就走了。 */
    public static final int DRY_DAYS = 3;
    /** 水没打够的那天，几个人里病倒一个：不洗手、喝沟里的水。 */
    public static final int DRY_SICK_SHARE = 3;
    /** 夜里没有灯烛。 */
    public static final int DARK_PENALTY = 5;
    /** 打不上水，比没有井还难受：井就在那儿。 */
    public static final int DRY_PENALTY = 10;
    /** 外面冷到这样，屋里又没有火，几个人里病倒一个。 */
    public static final double COLD_SICK_K = 278;
    public static final int COLD_SICK_SHARE = 6;

    // ---- 救火

    /** 一桶水，毫桶。 */
    public static final double PAIL_MB = 10;
    /** 泼出去打湿这么大一圈，格：十升水盖得住两三平方米的火。 */
    public static final int SPLASH = 1;

    /** 一样东西还够几天，值得说的分几档：今天就断、这几天要补、够用。 */
    public static final double URGENT_DAYS = 1, SHORT_DAYS = 5;

    private TownRules() {}
}
