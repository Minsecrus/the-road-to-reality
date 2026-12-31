package com.trtr.power;

import com.trtr.network.NetworkType;
import com.trtr.network.PowerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** 机械网络（docs/018 机械动力）：用轴相连的一组设备，每秒结算一次供需。 */
public final class MechanicalNetwork {
    public static final NetworkType<MechanicalBlockEntity, MechLink> TYPE = NetworkType.register("mechanical",
            (level, graph, component) -> PowerSettlement.settle(graph, component, pos -> NetworkType.awake(level, pos)));

    /** 立即结算 pos 所在的网络一秒并返回结果。游戏测试用。 */
    public static PowerSettlement.Result settle(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity && entity.ensureJoined()
                && TYPE.settle(level, pos)) {
            return entity.lastResult();
        }
        return PowerSettlement.Result.IDLE;
    }

    private MechanicalNetwork() {}
}
