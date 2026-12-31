package com.trtr.electric;

import com.trtr.network.ElectricNode;

/**
 * 接在电网上的方块实体。纯电气方块继承 {@link ElectricBlockEntity}；同时属于别的体系的
 * （发电机和电动机也是机械节点，电炉是炉窑）自己持有一个 {@link ElectricPort}。
 */
public interface ElectricEndpoint {
    /** 放进电网图里的节点。 */
    ElectricNode electricNode();

    /** 此刻是否导通。断开的开关、烧断的熔断器不与任何邻居相连。 */
    default boolean conducts() {
        return true;
    }

    /** 这一面接不接线。变压器线圈的铁芯那一面不接。 */
    default boolean connects(net.minecraft.core.Direction side) {
        return true;
    }

    /** 立即加入电网（onLoad 晚一刻才来）。 */
    boolean ensureElectricJoined();

    /** 邻居变了：连接与图里记的不一样就重新加入。 */
    void refreshElectricLinks();
}
