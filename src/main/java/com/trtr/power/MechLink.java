package com.trtr.power;

import com.trtr.network.PowerLink;
import com.trtr.network.PowerSettlement;

/** 机械连接：相邻部件直接相接，或一条皮带。 */
public enum MechLink implements PowerLink {
    DIRECT(0),
    BELT(PowerSettlement.BELT_LOSS);

    private final double loss;

    MechLink(double loss) {
        this.loss = loss;
    }

    @Override
    public double loss() {
        return loss;
    }
}
