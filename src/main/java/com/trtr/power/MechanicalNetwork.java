package com.trtr.power;

import com.trtr.network.NetworkType;
import com.trtr.network.PowerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** 机械网络（docs/018 机械动力）：用轴、齿轮、皮带相连的一组设备，每秒结算一次转速。 */
public final class MechanicalNetwork {
    public static final NetworkType<MechanicalBlockEntity, MechLink> TYPE = NetworkType.register("mechanical", (level, graph, component) -> {
        PowerSettlement.settle(graph, component, MechanicalNetwork::faceRatio, pos -> NetworkType.awake(level, pos));
        if (level instanceof ServerLevel server) ShaftMotion.send(server, graph, component);
    });

    private static double faceRatio(BlockPos pos, MechanicalBlockEntity part, BlockPos other) {
        BlockPos step = other.subtract(pos);
        return part.faceRatio(Direction.getNearest(step.getX(), step.getY(), step.getZ()));
    }

    /** 立即结算 pos 所在的网络一秒并返回那个部件的结果。游戏测试用。 */
    public static PowerSettlement.Result settle(Level level, BlockPos pos) {
        return settle(level, pos, 1);
    }

    /** 立即结算 seconds 秒：轴要几秒才转到稳。 */
    public static PowerSettlement.Result settle(Level level, BlockPos pos, int seconds) {
        PowerSettlement.Result result = PowerSettlement.Result.IDLE;
        for (int i = 0; i < seconds; i++) {
            result = level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity && entity.ensureJoined()
                    && TYPE.settle(level, pos) ? entity.lastResult() : PowerSettlement.Result.IDLE;
        }
        return result;
    }

    private MechanicalNetwork() {}
}
