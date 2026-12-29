package com.trtr.rockbreak;

import com.trtr.power.FacingShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 木棚子的横梁（docs/019 二）：贴着顶板横跨巷道，最长 3 格，两头搭在木支柱或岩壁上。
 * 一架撑住梁上方和沿巷道前后各一格的顶板，所以每 3 格立一架。
 */
public class TimberSetBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** 圆木梁，上面铺着背板贴住顶板。 */
    private static final VoxelShape SHAPE_X = Shapes.or(Block.box(0, 9, 5, 16, 15, 11), Block.box(0, 15, 0, 16, 16, 16));
    private static final VoxelShape SHAPE_Z = FacingShapes.clockwise(SHAPE_X);

    public TimberSetBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Across the gallery the player is looking down.
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? SHAPE_X : SHAPE_Z;
    }
}
