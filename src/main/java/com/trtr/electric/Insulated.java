package com.trtr.electric;

import com.trtr.network.ElectricNode;

/**
 * 有绕组、有绝缘皮的电网节点：会潮、会老、会漏电、会击穿（{@link com.trtr.process.Insulation}）。摇表和摸上去的手都找它。
 * 继承 {@link ElectricBlockEntity} 的设备声明一声就有了；自己拿着节点的，带一份 {@link DeviceInsulation}，每次结算叫它的 settled。
 */
public interface Insulated extends ElectricNode {
    DeviceInsulation skin();

    @Override
    default boolean working() {
        return skin().sound();
    }

    @Override
    default double leakOhms() {
        return skin().ohms();
    }

    @Override
    default void leaking(double amperes, double earthOhms) {
        skin().earthed(earthOhms);
    }
}
