package com.trtr.electric;

import java.util.function.BiFunction;

import com.trtr.block.RunningState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 汞弧整流器的方块：有电流通过时汞弧才亮。 */
public class RectifierBlock extends CoilBlock {
    /** 汞弧的紫光。 */
    private static final int ARC_LIGHT = 9;

    public RectifierBlock(Properties properties, Enum<?> kind, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties.lightLevel(state -> RunningState.light(state, ARC_LIGHT)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }
}
