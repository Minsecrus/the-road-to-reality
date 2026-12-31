package com.trtr.process;

import java.util.Set;

/** 工作防护（docs/020 第四节）：哪件装备对哪种危害减多少。 */
public final class ProtectionRules {
    /** 工业危害。产生危害的模块用它来查询。 */
    public enum Hazard {
        /** 锻造、浇铸时的火星和溅射。 */
        SPARKS,
        /** 空手拿热工件。 */
        HOT_ITEM,
        /** 踩热渣、生石灰。 */
        HOT_GROUND,
        /** 落石。 */
        FALLING_ROCK,
        /** 粉尘。 */
        DUST,
        /** 一氧化碳：没有装备能防。 */
        CARBON_MONOXIDE,
        /** 酸液溅出：涂蜡帆布围裙。 */
        ACID_SPLASH,
        /** 酸性气体、氯：木炭滤罐面具（滤罐有寿命）。 */
        ACID_GAS,
        /** 直视白热的炉火、电弧：护目镜。 */
        GLARE,
        /** 碎石屑、碱液溅进眼里：护目镜。 */
        EYE_SPLASH,
        /** 碰到带电裸线（低压）：橡胶手套。电压上限见 {@link PolymerRules#GLOVES_MAX_VOLTS}，由电气方查。 */
        SHOCK
    }

    public enum Gear { APRON, GLOVES, BOOTS, HAT, MASK, WAXED_APRON, FILTER_MASK, GOGGLES, RUBBER_GLOVES }

    /** 看炉口伤眼的起点：橙黄火（docs/012 火色表第五档）。 */
    public static final double GLARE_K = 1300;

    /** 皮手套能拿的工件温度上限。 */
    public static final double GLOVES_MAX_K = 600;
    /** 空手能拿的温度上限。 */
    public static final double BARE_HAND_MAX_K = 330;

    /** 减免比例 0～1。 */
    public static double reduction(Hazard hazard, Set<Gear> worn) {
        return switch (hazard) {
            case SPARKS -> worn.contains(Gear.APRON) ? 0.8 : 0;
            case HOT_ITEM -> worn.contains(Gear.GLOVES) ? 1 : 0;
            case HOT_GROUND -> worn.contains(Gear.BOOTS) ? 1 : 0;
            case FALLING_ROCK -> worn.contains(Gear.HAT) ? 0.5 : 0;
            case DUST -> worn.contains(Gear.MASK) ? 0.5 : 0;
            case CARBON_MONOXIDE -> 0;
            case ACID_SPLASH -> worn.contains(Gear.WAXED_APRON) ? 1 : 0;
            case ACID_GAS -> worn.contains(Gear.FILTER_MASK) ? 1 : 0;
            case GLARE, EYE_SPLASH -> worn.contains(Gear.GOGGLES) ? 1 : 0;
            case SHOCK -> worn.contains(Gear.RUBBER_GLOVES) ? 1 : 0;
        };
    }

    public static boolean canHandle(double temperatureK, Set<Gear> worn) {
        return temperatureK < (worn.contains(Gear.GLOVES) ? GLOVES_MAX_K : BARE_HAND_MAX_K);
    }

    private ProtectionRules() {}
}
