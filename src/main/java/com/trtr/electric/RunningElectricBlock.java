package com.trtr.electric;

import java.util.function.BiFunction;
import com.trtr.block.RunningState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 看得出热不热的电气设备：电炉和熔盐槽。 */
public class RunningElectricBlock extends ElectricBlock {
    public RunningElectricBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory, int light) {
        super(properties.lightLevel(state -> RunningState.light(state, light)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }
}
