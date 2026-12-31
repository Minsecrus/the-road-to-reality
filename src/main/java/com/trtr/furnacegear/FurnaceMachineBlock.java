package com.trtr.furnacegear;

import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 高炉边上的接轴机器：朝玩家面对的方向放，比较器读它量的那样东西（炉缸里的铁、渣，炉身里的料面）。 */
public class FurnaceMachineBlock extends MachineBlock {
    private final ToIntFunction<BlockEntity> gauge;

    public FurnaceMachineBlock(Properties properties, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory,
            ToIntFunction<BlockEntity> gauge) {
        super(properties, shape, factory);
        this.gauge = gauge;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        return entity == null ? 0 : gauge.applyAsInt(entity);
    }
}
