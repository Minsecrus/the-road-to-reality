package com.trtr.power;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 上击水轮。UP、DOWN 记着上下是不是同轴向的另一格轮子，只管外观：叠起来的几格画成一整圈连着的水斗，
 * 而不是几只摞在一起的小轮。功率与它们无关。
 */
public class OvershotWheelBlock extends WheelBlock {
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    public OvershotWheelBlock(Properties properties) {
        super(properties, SourceBlockEntity.Kind.OVERSHOT);
        registerDefaultState(defaultBlockState().setValue(UP, false).setValue(DOWN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(UP, DOWN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockGetter level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = super.getStateForPlacement(context);
        return state.setValue(UP, joins(state, level.getBlockState(pos.above())))
                .setValue(DOWN, joins(state, level.getBlockState(pos.below())));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos,
            BlockPos neighborPos) {
        return switch (side) {
            case UP -> state.setValue(UP, joins(state, neighbor));
            case DOWN -> state.setValue(DOWN, joins(state, neighbor));
            default -> state;
        };
    }

    private boolean joins(BlockState state, BlockState other) {
        return other.is(this) && other.getValue(AXIS) == state.getValue(AXIS);
    }
}
