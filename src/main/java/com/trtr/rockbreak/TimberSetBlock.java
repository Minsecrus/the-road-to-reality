package com.trtr.rockbreak;

import com.trtr.block.FacingShapes;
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
    /** 正下方是木支柱：梁和柱帽之间垫着木垛。只管外观和外形，承载判定仍由 RoofCollapse 看方块。 */
    public static final BooleanProperty PROPPED = BooleanProperty.create("propped");
    /** 圆木梁，上面铺着背板贴住顶板。 */
    private static final VoxelShape SHAPE_X = Shapes.or(Block.box(0, 9, 5, 16, 15, 11), Block.box(0, 15, 0, 16, 16, 16));
    private static final VoxelShape SHAPE_Z = FacingShapes.of(SHAPE_X).get(Direction.EAST);
    private static final VoxelShape CRIB = Block.box(4, 0, 4, 12, 9, 12);
    private static final VoxelShape PROPPED_X = Shapes.or(SHAPE_X, CRIB);
    private static final VoxelShape PROPPED_Z = Shapes.or(SHAPE_Z, CRIB);

    public TimberSetBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(PROPPED, false).setValue(TimberRot.TARRED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, PROPPED, TimberRot.TARRED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        // Across the gallery the player is looking down.
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis())
                .setValue(PROPPED, context.getLevel().getBlockState(context.getClickedPos().below()).getBlock() instanceof TimberPropBlock);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos,
            BlockPos neighborPos) {
        return side == Direction.DOWN ? state.setValue(PROPPED, neighbor.getBlock() instanceof TimberPropBlock) : state;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(TimberRot.TARRED);
    }

    @Override
    protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos,
            net.minecraft.util.RandomSource random) {
        TimberRot.randomTick(state, level, pos, random);
    }

    @Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state,
            net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand, net.minecraft.world.phys.BlockHitResult hit) {
        return TimberRot.tar(stack, state, level, pos, player);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean alongX = state.getValue(AXIS) == Direction.Axis.X;
        if (state.getValue(PROPPED)) return alongX ? PROPPED_X : PROPPED_Z;
        return alongX ? SHAPE_X : SHAPE_Z;
    }
}
