package com.trtr.power;

import com.trtr.network.PowerLink;

/** 机械连接：相邻部件直接咬死，或一条皮带。 */
public enum MechLink implements PowerLink {
    DIRECT, BELT;

    @Override
    public boolean belt() {
        return this == BELT;
    }
}
