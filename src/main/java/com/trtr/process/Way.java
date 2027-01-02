package com.trtr.process;

/**
 * 两地之间真的走过一趟的一条路：各种路面各有多少格。路绕远了就长，中间断了一截没修就是一截野地，
 * 自家门口铺得再好也只算自家门口那一段。
 *
 * @param rail  骑着轨道走的
 * @param water 坐船走的
 */
public record Way(double wild, double earth, double gravel, double paved, double rail, double water) {
    /** 没人量过的路：山路要绕，走的比直线长三成（城镇之间的道路长度一般是直线的 1.2～1.4 倍）。 */
    public static final double DETOUR = 1.3;
    /** 走水路的一趟，上船下船、在码头走动的那几步不算断了水路。 */
    private static final double ON_FOOT = 0.1;

    public static Way untrodden(double distance) {
        return new Way(distance * DETOUR, 0, 0, 0, 0, 0);
    }

    public double length() {
        return wild + earth + gravel + paved + rail + water;
    }

    public double land() {
        return length() - water;
    }

    /** 全程在水上。 */
    public boolean navigable() {
        return water > 0 && land() <= ON_FOOT * length();
    }

    /** 陆路的平均质量，0（野地）～1（全程石板）。沿着铁轨走，脚下还是野地。 */
    public double quality() {
        double land = land();
        return land <= 0 ? 0 : (earth * RoadRules.Surface.EARTH.quality() + gravel * RoadRules.Surface.GRAVEL.quality()
                + paved * RoadRules.Surface.PAVED.quality()) / land;
    }

    /** 最坏的那一段是什么路面：车装得下多重由它定。不到五十分之一的零碎不算。 */
    public RoadRules.Surface worst() {
        double scrap = land() / 50;
        return wild + rail > scrap ? RoadRules.Surface.NONE : earth > scrap ? RoadRules.Surface.EARTH
                : gravel > scrap ? RoadRules.Surface.GRAVEL : RoadRules.Surface.PAVED;
    }

    /** 空手走完要多少刻。 */
    public double walkTicks() {
        return RoadRules.TICKS_PER_BLOCK * (wild + rail + water / RoadRules.WATER_SPEED + earth / RoadRules.Surface.EARTH.speed()
                + gravel / RoadRules.Surface.GRAVEL.speed() + paved / RoadRules.Surface.PAVED.speed());
    }

    /** beast 拉着装了 kg 千克的车走完要多少刻；水面过不去，照野地绕。 */
    public double cartTicks(Muscle.Beast beast, double kg) {
        return stretch(wild + rail + water, RoadRules.Surface.NONE, beast, kg) + stretch(earth, RoadRules.Surface.EARTH, beast, kg)
                + stretch(gravel, RoadRules.Surface.GRAVEL, beast, kg) + stretch(paved, RoadRules.Surface.PAVED, beast, kg);
    }

    private static double stretch(double metres, RoadRules.Surface surface, Muscle.Beast beast, double kg) {
        return 20 * metres / HaulageRules.cartSpeed(EngineRules.rolling(surface), beast, kg);
    }
}
