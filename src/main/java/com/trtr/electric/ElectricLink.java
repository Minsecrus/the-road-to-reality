package com.trtr.electric;

/** 电网的连接：相邻的电气方块直接相接，电阻记在节点上；电杆之间的一档架空线自己有电阻（{@link com.trtr.network.LineLink}）。 */
public interface ElectricLink {
    ElectricLink DIRECT = new ElectricLink() {};
}
