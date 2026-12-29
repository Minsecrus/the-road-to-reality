package com.trtr.process;

/**
 * 气候规则（docs/013 水力、017 冷脆、018 风车）：群系冷暖与季节怎样合成"封冻""冬季"和风力系数。
 * 纯规则；没有季节系统时 season 传 null，结果与只看群系的旧行为一致。
 */
public final class ClimateRules {
    public enum Season { SPRING, SUMMER, AUTUMN, WINTER }

    /** 风车的季节系数：冬季风大，夏季风小，幅度不大。 */
    public static final double WIND_WINTER = 1.15;
    public static final double WIND_SPRING = 1.05;
    public static final double WIND_SUMMER = 0.9;
    public static final double WIND_AUTUMN = 1.0;

    /**
     * 水面是否封冻、含磷铁是否冷脆。
     *
     * @param coldBiome 群系冷到会下雪
     * @param seasonal  该处有四季（热带群系、没有季节的维度为 false）
     * @param season    当前季节；没有季节系统为 null
     */
    public static boolean freezing(boolean coldBiome, boolean seasonal, Season season) {
        return coldBiome || (seasonal && season == Season.WINTER);
    }

    /** 是否冬季：有四季的地方看季节，其余地方只有终年寒冷的群系算。 */
    public static boolean winter(boolean coldBiome, boolean seasonal, Season season) {
        return seasonal && season != null ? season == Season.WINTER : coldBiome;
    }

    /** 风车功率的季节系数；没有四季的地方恒为 1。 */
    public static double windFactor(boolean seasonal, Season season) {
        if (!seasonal || season == null) return 1.0;
        return switch (season) {
            case WINTER -> WIND_WINTER;
            case SPRING -> WIND_SPRING;
            case SUMMER -> WIND_SUMMER;
            case AUTUMN -> WIND_AUTUMN;
        };
    }

    private ClimateRules() {}
}
