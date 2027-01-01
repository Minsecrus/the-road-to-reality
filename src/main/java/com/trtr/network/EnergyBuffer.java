package com.trtr.network;

/** 电网里的储能件：蓄电池组。单位焦耳。机械网络的动能存在转动件自己的转速里，见 {@link PowerNode#speed}。 */
public interface EnergyBuffer {
    double storedJoules();

    double capacityJoules();

    void setStoredJoules(double joules);
}
