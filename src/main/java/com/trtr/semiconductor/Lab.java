package com.trtr.semiconductor;

/** 几台设备共用的数。 */
final class Lab {
    /** 二氧化锗用氢还原的温度，K；高过 1000 K 先还原成一氧化锗升华跑掉两成。 */
    static final double REDUCTION_K = 900;
    static final double SUBLIMING_K = 1000;
    static final double SUBLIMED = 0.2;
    /** 一粒掺杂丸里的原子数：一微摩尔。 */
    static final double PELLET_ATOMS = 6.022e17;
    /** 一瓶提纯过的氯化物，mol。 */
    static final double SILANE_BOTTLE_MOL = 5;
    static final double GERMANE_BOTTLE_MOL = 0.5;

    private Lab() {}
}
