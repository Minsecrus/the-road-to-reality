package com.trtr.network;

/**
 * 机械网络的节点（docs/018 机械动力）。传动件给出损耗，动力源给出功率，负载给出额定功率；
 * 每秒结算后 {@link #settled} 被调用一次，端点在里面干一秒的活。
 */
public interface PowerNode {
    /** 此刻能提供的功率，瓦。每次结算只调用一次。 */
    default double supplyWatts() {
        return 0;
    }

    /** 此刻需要的额定功率，瓦。每次结算只调用一次。 */
    default double demandWatts() {
        return 0;
    }

    /** 功率经过这个部件损失的比例：木轴 0.01，铁轴 0.003，齿轮箱 0.03。 */
    default double loss() {
        return 0;
    }

    /** 飞轮之类的储能件；没有返回 null。 */
    default EnergyBuffer buffer() {
        return null;
    }

    /** 结算结果写回：ratio 是可用比例（0 或 0.3～1）。 */
    default void settled(PowerSettlement.Result result) {
    }
}
