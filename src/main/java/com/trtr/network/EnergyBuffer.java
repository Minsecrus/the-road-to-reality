package com.trtr.network;

/** 网络里的储能件：飞轮（机械）、蓄电池组（电）。单位焦耳。 */
public interface EnergyBuffer {
    double storedJoules();

    double capacityJoules();

    void setStoredJoules(double joules);

    /** 充电时一秒最多吃得下多少，W。 */
    default double chargeWatts() {
        return Double.POSITIVE_INFINITY;
    }
}
