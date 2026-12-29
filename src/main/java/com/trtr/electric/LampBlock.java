package com.trtr.electric;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 电灯：亮度记在方块状态里，由方块实体按供电比例改。 */
public class LampBlock extends ElectricBlock {
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 15);

    public LampBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties.lightLevel(state -> state.getValue(LEVEL)), kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(LEVEL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEVEL);
    }
}
