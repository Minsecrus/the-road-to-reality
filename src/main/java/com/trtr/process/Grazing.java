package com.trtr.process;

/**
 * 草场和牲口（docs/020 轮牧）。纯规则：草按干物质 kg 记，一格地 1 m²；牲口吃草，留下一点长肉产奶，其余还回地里。
 */
public final class Grazing {
    /** 一格草最多长到多高，kg 干草：每公顷 4 吨，再高底下的叶子就枯了。 */
    public static final double FULL_KG = 0.4;
    /** 没人放牧的野草地。 */
    public static final double WILD_KG = 0.3;
    /** 啃到这里还剩半截叶子，长得回来：每公顷 1 吨，和牧场管理里的留茬一样。割草也割到这里为止。 */
    public static final double STUBBLE_KG = 0.1;
    /** 啃到这里草根就死了，露出土来。 */
    public static final double BARE_KG = 0.02;
    /** 草长得这么高，看得出一丛一丛的；啃到一半以下就没有了。 */
    public static final double TUSSOCK_KG = 0.28, GRAZED_KG = 0.18;
    /**
     * 草自己越密长得越快，满了就停（逻辑斯蒂曲线），所以啃到见土的比留着半截的慢得多。最快时一天翻一番多，
     * 从留茬长回能放牧要两三天：现实是二三十天，一季当一年按比例压短（为玩而定）。
     */
    private static final double RATE_PER_DAY = 1.0;
    /** 牧草的成分，干物质的百分数：营养期的禾草含氮 2%、磷 0.3%、钾 2%。 */
    private static final Nutrients PER_KG = Nutrients.ofMass(1, 2, 0.3, 2);
    /** 牧草低于 5 ℃ 不长。 */
    public static final double GROWS_ABOVE_K = 278;

    /** 草长 days 天以后有多少。warmth 是冷暖给的快慢（0～1.5），fed 是地里的氮供得上几成。 */
    public static double grown(double kg, double warmth, double fed, double days) {
        if (kg <= 0 || days <= 0) return kg;
        double rate = RATE_PER_DAY * warmth * (0.2 + 0.8 * Math.min(1, fed));
        return FULL_KG / (1 + (FULL_KG / kg - 1) * Math.exp(-rate * days));
    }

    public static Nutrients nutrients(double kg) {
        return PER_KG.times(kg);
    }

    // ---- 牲口身上

    /** 吃进去的氮、磷有这么多长成肉、挤成奶，钾几乎全排出来。肉牛留 5%～20%，奶牛的奶里有四分之一。 */
    private static final double KEEPS = 0.2, KEEPS_K = 0.05;
    /** 一桶奶（1 L）：蛋白质 3.3%，合氮 5.3 g；磷 0.9 g，钾 1.5 g。 */
    public static final Nutrients MILK = new Nutrients(0.38, 0.03, 0.038);
    /** 膘跟着口粮走：只吃得上六成，就慢慢瘦到六成。一口不吃，这么多天掉光。 */
    public static final double ENDURES_DAYS = 5;
    /** 掉光了，吃饱要这么多天才养回来。 */
    public static final double RECOVERS_DAYS = 3;
    /** 膘剩不到一半：不发情、不下奶、不长个，宰了也没多少肉。 */
    public static final double THIN = 0.5;

    /** 吃进去的这些里，要长的牲口留在身上的。 */
    public static Nutrients kept(Nutrients eaten) {
        return new Nutrients(eaten.n() * KEEPS, eaten.p() * KEEPS, eaten.k() * KEEPS_K);
    }

    private Grazing() {}
}
