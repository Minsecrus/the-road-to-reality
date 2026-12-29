package com.trtr.network;

/** 网络里的储能件：飞轮（机械）、蓄电池组（电）。单位焦耳。 */
public interface EnergyBuffer {
    double storedJoules();

    double capacityJoules();

    void setStoredJoules(double joules);
}
