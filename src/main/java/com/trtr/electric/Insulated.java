package com.trtr.electric;

/** 有绕组、有绝缘皮的电网节点：会潮、会老、会漏电、会击穿（{@link com.trtr.process.Insulation}）。摇表和摸上去的手都找它。 */
public interface Insulated {
    DeviceInsulation skin();
}
