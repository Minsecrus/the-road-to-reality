package com.trtr.process;

/**
 * 水里的鱼（docs/020 鱼塘）。纯规则：一片水养得起多少鱼，看肥、看氧、看冷热；打走多少少多少，留着的按年头长回来。
 *
 * <p>水一肥，浮游生物多了，鱼也多：施粪、撒麸皮的塘比天然的湖多出好几倍（中国的桑基鱼塘、欧洲修道院的鲤鱼塘都这样养）。
 * 可是藻到了夜里只耗氧不出氧，天一热水里又溶不下多少氧，死水塘肥过了头，一个闷热的早晨就翻塘，鱼全浮上来。
 * 流水带着氧，不怕这一条。
 */
public final class Fishery {
    /** 一片区块那么大的天然水养得起的鱼，kg：贫瘠的湖和河每公顷三百公斤上下。 */
    public static final double NATURAL_KG = 8;
    /** 肥了最多多养几倍：喂足的鱼塘每公顷两三吨。肥分到这么多（折成氮的 mol，和藻华同一把尺）长到一半。 */
    public static final double FED_TIMES = 5, FED_HALF = 25;
    /** 鱼一年长回缺的多快（逻辑斯蒂增长率，1/年）：常见淡水鱼一两年成熟。年按土地的钟。 */
    public static final double GROWS_PER_YEAR = 1.5;
    /** 一条鱼多重，kg。 */
    public static final double FISH_KG = 0.4;

    /** 这个水温下水里最多溶多少氧，mg/L（淡水，一个大气压；APHA 的多项式拟合）。 */
    public static double oxygenSaturation(double waterK) {
        double t = Math.max(0, Math.min(40, waterK - 273.15));
        return 14.62 - 0.3898 * t + 0.006969 * t * t - 5.897e-5 * t * t * t;
    }

    /** 天亮前最缺氧的时候水里还有多少，mg/L：藻吃掉一夜的氧，死水里满了藻华差不多耗掉七个毫克（富营养的塘天亮前常见一两个毫克），流水里只有两成。 */
    public static double dawnOxygen(double waterK, double nutrients, boolean running) {
        double eaten = 7 * Math.max(0, nutrients) / PollutionRules.ALGAE_FULL * (running ? 0.2 : 1);
        return Math.max(0, oxygenSaturation(waterK) - eaten);
    }

    /** 氧够不够鱼活：五毫克以上不碍事，两毫克以下死光。 */
    public static double oxygenFactor(double dawnMgPerL) {
        return Math.max(0, Math.min(1, (dawnMgPerL - 2) / 3));
    }

    /** 冷水的鱼（鲑、鳕）和暖水的鱼：最适与极限水温，K。 */
    public enum Kind {
        COLD(275, 285, 297), WARM(283, 300, 308);

        final double minK, optK, maxK;

        Kind(double minK, double optK, double maxK) {
            this.minK = minK;
            this.optK = optK;
            this.maxK = maxK;
        }

        /** 这个水温下长得动几成。 */
        public double warmth(double waterK) {
            if (waterK <= minK || waterK >= maxK) return 0;
            return waterK < optK ? (waterK - minK) / (optK - minK) : (maxK - waterK) / (maxK - optK);
        }
    }

    /** 这片水养得起多少鱼，kg。other 是别的污染（浑水、重金属、汞）留下的几成。 */
    public static double capacity(Kind kind, double waterK, double nutrients, boolean running, double other) {
        double fed = 1 + (FED_TIMES - 1) * Math.max(0, nutrients) / (Math.max(0, nutrients) + FED_HALF);
        return NATURAL_KG * fed * oxygenFactor(dawnOxygen(waterK, nutrients, running)) * Math.max(0, other) * (kind.warmth(waterK) > 0 ? 1 : 0);
    }

    /** 过了 years 年：少了的按逻辑斯蒂长回来；多过养得起的（翻塘、水变脏）很快死到养得起为止。 */
    public static double grow(double kg, double capacity, double years, double warmth) {
        if (capacity <= 0) return 0;
        if (kg > capacity) return capacity + (kg - capacity) * Math.exp(-years * 50);
        if (kg <= 0) return 0;
        double r = GROWS_PER_YEAR * warmth;
        return capacity / (1 + (capacity / kg - 1) * Math.exp(-r * years));
    }

    private Fishery() {}
}
