package com.trtr.synthesis;

import java.util.function.BiFunction;

import com.trtr.block.RunningState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** 看得出点没点着的设备：发生炉、氨氧化炉、盛着钢水的钢包。 */
public class RunningSynthesisBlock extends SynthesisBlock {
    public RunningSynthesisBlock(Properties properties, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory, int light) {
        super(properties.lightLevel(state -> RunningState.light(state, light)), factory);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }
}
