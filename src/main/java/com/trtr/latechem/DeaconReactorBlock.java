package com.trtr.latechem;

import java.util.function.Supplier;

import com.trtr.block.RunningState;
import com.trtr.chemworks.DeviceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 迪肯炉的方块（docs/014 M4e 的外观一段）：床在温度窗口里、装着催化剂、有气可过时 {@code running} 为真，
 * 炉门透出火光。不用原版 lit：上面的设备不该把它当火源。
 */
public class DeaconReactorBlock extends DeviceBlock {
    public DeaconReactorBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type, VoxelShape shape) {
        super(properties.lightLevel(state -> RunningState.light(state, 9)), type, shape);
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(RunningState.RUNNING);
    }
}
