package com.trtr.process;

/**
 * 木柴里的水。刚伐下来的木头，水有干木头八成重；风干到一两成就算干柴（森林手册：阔叶材湿材含水 60%～100%，风干材 15%～20%）。
 * 水不烧，还要吃热变成汽，所以湿柴的火又凉又冒白汽。
 */
public final class WoodDrying {
    /** 一份木柴的干重、湿柴里多出来的水，kg。 */
    public static final double DRY_KG = 2 * 0.1621;
    public static final double WATER_KG = 0.8 * DRY_KG;
    public static final double WATER_MOL = WATER_KG * 1000 / 18.015;
    /** 一垛四份。 */
    public static final double STACK_WATER_KG = 4 * WATER_KG;
    /** 把木头里 1 kg 常温的水变成汽要的热，J。 */
    public static final double BOIL_J_PER_KG = 1000 * (Solutions.VAPORISATION_J_PER_MB + 80 * Solutions.SPECIFIC_HEAT);
    /** 露天的一垛柴，平原平均的天气里晾干要几秒：为玩取一个游戏日，真的要几个月。 */
    public static final double STACK_SECONDS = 1200;
    /** 摊在晾架上的一抱柴四面通风，快到三分之一天。 */
    public static final int RACK_TICKS = 8000;
    /** 码在地上、只有底下不通风的一垛露着五面。 */
    private static final double FACES = 5;

    /** 晾了 seconds 秒少了多少水。power 是 {@link AirTemperature#drying}，openFaces 是露着几面。 */
    public static double airedKg(double seconds, double power, int openFaces) {
        return STACK_WATER_KG * seconds / STACK_SECONDS * Math.max(0, power) * Math.min(1, openFaces / FACES);
    }

    private WoodDrying() {}
}
