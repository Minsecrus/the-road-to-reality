package com.trtr.rockbreak;

import com.trtr.block.FacingShapes;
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
 * 铁、钢支架的横梁（docs/019 二：跨 5 格）。工字钢贴着顶板横跨巷道，最长 5 格，两头要有腿或顶着岩壁；
 * 撑住梁上方和沿巷道前后各一格。不腐朽。轧机轧的大梁是更高的同一种梁：熟铁跨 8 格，钢跨 10 格。
 * 承载判定在 {@link RoofCollapse#steelBears}。
 */
public class SteelSupportBlock extends Block {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** 工字钢：上下两片翼缘，中间一道腹板。 */
    private static final VoxelShape SHAPE_X = Shapes.or(Block.box(0, 14.5, 4, 16, 16, 12), Block.box(0, 8.5, 6.5, 16, 14.5, 9.5),
            Block.box(0, 7, 4, 16, 8.5, 12));
    private static final VoxelShape SHAPE_Z = FacingShapes.of(SHAPE_X).get(Direction.EAST);
    private static final VoxelShape GIRDER_X = Shapes.or(Block.box(0, 14, 2, 16, 16, 14), Block.box(0, 4, 6.5, 16, 14, 9.5),
            Block.box(0, 2, 2, 16, 4, 14));
    private static final VoxelShape GIRDER_Z = FacingShapes.of(GIRDER_X).get(Direction.EAST);

    private final int span;

    /** span：这种梁最长几格。 */
    public SteelSupportBlock(Properties properties, int span) {
        super(properties);
        this.span = span;
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X));
    }

    public int span() {
        return span;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean x = state.getValue(AXIS) == Direction.Axis.X;
        return span > com.trtr.process.RoofStability.STEEL_SUPPORT_SPAN ? x ? GIRDER_X : GIRDER_Z : x ? SHAPE_X : SHAPE_Z;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
