package com.trtr.network;

/** 电网里的储能件：蓄电池组。单位焦耳。机械网络的动能存在转动件自己的转速里，见 {@link PowerNode#speed}。 */
public interface EnergyBuffer {
    double storedJoules();

    double capacityJoules();

    void setStoredJoules(double joules);

    /** 放电时最多送得出多少，W：蓄电池有内阻，拖得太狠电压就塌了。 */
    default double dischargeWatts() {
        return Double.POSITIVE_INFINITY;
    }

    /** 充电时一秒最多吃得下多少，W。 */
    default double chargeWatts() {
        return Double.POSITIVE_INFINITY;
    }
}
