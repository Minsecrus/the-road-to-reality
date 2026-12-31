package com.trtr.vacuum;

/** 接在真空管路上的设备：挨着就算接上。 */
public interface VacuumPart {
    /** 前级泵此刻的抽速，L/s；不是泵或没在转是 0。 */
    default double foreSpeed() {
        return 0;
    }

    /** 前级泵抽得到的底，Pa。 */
    default double forePa() {
        return VacuumRules.AIR_PA;
    }

    /** 扩散泵：汞烧开了没有。 */
    default boolean boiling() {
        return false;
    }

    /** 扩散泵抽得到的底，Pa。 */
    default double boosterPa() {
        return VacuumRules.AIR_PA;
    }

    /** 有没有正在抽的活。泵据此决定转不转。 */
    default boolean pumping() {
        return false;
    }

    default boolean gauge() {
        return false;
    }
}
