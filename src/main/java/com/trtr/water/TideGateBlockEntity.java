package com.trtr.water;

import java.util.List;

import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 活门闸每秒看一眼两边的水。什么也不用记。 */
public class TideGateBlockEntity extends BlockEntity {
    /** 一格见方的门掀开，水过得去的口子，m²；孔口的流量系数。 */
    private static final double OPENING = 0.8, ORIFICE = 0.6;
    /** 水头不到这么一点，门板自己的重量就把它压上了，格。 */
    private static final double LIFTS = 0.05;

    public TideGateBlockEntity(BlockPos pos, BlockState state) {
        super(WaterModule.TIDE_GATE_ENTITY.get(), pos, state);
    }

    private double head(ServerLevel level) {
        Direction front = getBlockState().getValue(TideGateBlock.FACING);
        List<BlockPos> here = List.of(worldPosition);
        return LockGateBlock.stand(level, here, front).level() - LockGateBlock.stand(level, here, front.getOpposite()).level();
    }

    /** 过一秒的水，返回过了多少，mB。 */
    public double second(ServerLevel level) {
        BlockState state = getBlockState();
        Direction front = state.getValue(TideGateBlock.FACING);
        List<BlockPos> here = List.of(worldPosition);
        LockGateBlock.Stand outside = LockGateBlock.stand(level, here, front), inside = LockGateBlock.stand(level, here, front.getOpposite());
        double head = outside.level() - inside.level(), passed = 0;
        BlockPos behind = worldPosition.relative(front.getOpposite());
        if (!state.getValue(TideGateBlock.POWERED) && head > LIFTS && outside.at() != null && Waters.open(level, behind)) {
            BlockPos into = Waters.over(level, behind);
            double wanted = Math.min(LockGateBlock.uneven(outside, inside), WaterScale.mbPerSecond(ORIFICE * OPENING * Math.sqrt(2 * 9.81 * head)));
            wanted = Math.min(wanted, Math.min(Waters.room(level, into), Waters.available(level, outside.at(), worldPosition)));
            if (wanted > 1) {
                var water = Waters.draw(level, outside.at(), wanted, worldPosition);
                passed = Waters.release(level, into, water, worldPosition);
                Waters.jet(level, behind, head, passed);
                Waters.recheck(level);
            }
        }
        TideGateBlock.swing(level, worldPosition, state, passed > 1);
        return passed;
    }

    Component status(ServerLevel level) {
        if (getBlockState().getValue(TideGateBlock.POWERED)) return Component.translatable("sense.trtr.tide_gate.barred");
        double head = head(level);
        String by = String.format(java.util.Locale.ROOT, "%.1f", Math.abs(head));
        return Component.translatable("sense.trtr.tide_gate." + (getBlockState().getValue(TideGateBlock.OPEN) ? "running" : head < -LIFTS ? "held" : "slack"), by);
    }
}
