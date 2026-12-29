package com.trtr.electric;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 闸刀开关和熔断器：断开（拉起闸刀、熔丝烧断）看得见。通断本身记在方块实体里。 */
public class SwitchBlock extends ElectricBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    public SwitchBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }
}
