package com.trtr.fluid;

/**
 * 机械负载（docs/018「机械动力」）在本模块这一侧的最小接口。机械网络每秒结算时：
 * 先问 {@link #requestedWatts()}（额定转速下的功率），再把这一秒的转速比额定转速交给 {@link #supplied}。
 * 泵的方块实体实现它；机械网络模块接入时只需要认这个接口。
 */
public interface PowerConsumer {
    double requestedWatts();

    void supplied(double ratio);
}
