package com.trtr.grid;

import com.trtr.electric.ElectricNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 架线的支架。线、瓷瓶的数量、朝向都记在 {@link LineData}；方块状态只照着画。 */
public abstract class SupportBlock extends Block implements EntityBlock {
    private static final IntegerProperty UP_TO_3 = IntegerProperty.create("insulators", 0, 3);
    private static final IntegerProperty UP_TO_8 = IntegerProperty.create("insulators", 0, 8);
    /** 横担的朝向，每格 45°，见 {@link LineEnd#turn}。 */
    public static final IntegerProperty TURN = IntegerProperty.create("turn", 0, 3);

    public final SupportKind kind;

    protected SupportBlock(Properties properties, SupportKind kind) {
        super(properties);
        this.kind = kind;
    }

    protected abstract IntegerProperty insulators();

    protected abstract int turnOf(BlockState state);

    protected abstract BlockState turned(BlockState state, int turn);

    public BlockState shown(BlockState state, int turn, int layers) {
        return turned(state, turn).setValue(insulators(), layers);
    }

    LineSupport support(ServerLevel level, BlockPos pos, BlockState state) {
        return LineData.get(level).register(pos, kind, turnOf(state), state.getValue(insulators()));
    }

    /** 装在杆顶、塔顶的横担。 */
    public abstract static class Crossarm extends SupportBlock {
        private final VoxelShape post, along, across;

        protected Crossarm(Properties properties, SupportKind kind, VoxelShape post, VoxelShape along, VoxelShape across) {
            super(properties, kind);
            this.post = post;
            this.along = Shapes.or(post, along);
            this.across = Shapes.or(post, across);
            registerDefaultState(defaultBlockState().setValue(TURN, 0).setValue(insulators(), 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(TURN, insulators());
        }

        @Override
        protected int turnOf(BlockState state) {
            return state.getValue(TURN);
        }

        @Override
        protected BlockState turned(BlockState state, int turn) {
            return state.setValue(TURN, Math.floorMod(turn, 4));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(TURN, LineEnd.turnFor(Vec3.directionFromRotation(0, context.getRotation()), null));
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            int turn = state.getValue(TURN);
            return turn == 0 ? along : turn == 2 ? across : post;
        }

        @Override
        protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return hasCollision ? post : Shapes.empty();
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            BlockState below = level.getBlockState(pos.below());
            return below.getBlock() instanceof MastBlock mast ? mast.carries(this) : below.isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected Direction foot(BlockState state) {
            return Direction.DOWN;
        }
    }

    public static final class PoleHead extends Crossarm {
        public PoleHead(Properties properties) {
            super(properties, SupportKind.POLE, Block.box(5, 0, 5, 11, 16, 11), Block.box(0, 5, 6, 16, 8, 10), Block.box(6, 5, 0, 10, 8, 16));
        }

        @Override
        protected IntegerProperty insulators() {
            return UP_TO_3;
        }
    }

    public static final class TowerHead extends Crossarm {
        public TowerHead(Properties properties) {
            super(properties, SupportKind.TOWER, Block.box(4, 0, 4, 12, 16, 12), Block.box(0, 3, 5, 16, 7, 11), Block.box(5, 3, 0, 11, 7, 16));
        }

        @Override
        protected IntegerProperty insulators() {
            return UP_TO_8;
        }
    }

    /** 瓷套管：装在墙上、屋顶、机器上，线从这里进出。 */
    public static final class Bushing extends SupportBlock {
        private static final DirectionProperty FACING = BlockStateProperties.FACING;
        private static final VoxelShape[] SHAPES = {Block.box(4, 4, 4, 12, 16, 12), Block.box(4, 0, 4, 12, 12, 12), Block.box(4, 4, 4, 12, 12, 16),
                Block.box(4, 4, 0, 12, 12, 12), Block.box(4, 4, 4, 16, 12, 12), Block.box(0, 4, 4, 12, 12, 12)};

        public Bushing(Properties properties) {
            super(properties, SupportKind.BUSHING);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.UP).setValue(UP_TO_8, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, UP_TO_8);
        }

        @Override
        protected IntegerProperty insulators() {
            return UP_TO_8;
        }

        @Override
        protected int turnOf(BlockState state) {
            return state.getValue(FACING).get3DDataValue();
        }

        @Override
        protected BlockState turned(BlockState state, int turn) {
            return state; // it stays the way it was screwed on
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getClickedFace());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(FACING).get3DDataValue()];
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            Direction foot = foot(state);
            return canSupportCenter(level, pos.relative(foot), foot.getOpposite());
        }

        @Override
        protected Direction foot(BlockState state) {
            return state.getValue(FACING).getOpposite();
        }
    }

    /** 靠哪一边撑着。 */
    protected abstract Direction foot(BlockState state);

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return side == foot(state) && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, side, neighbour, level, pos, neighbourPos);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SupportBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof SupportBlockEntity support) support.ensureElectricJoined();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof SupportBlockEntity support) || !support.wants(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) support.use(player, hand, stack);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SupportBlockEntity support) support.useEmpty(player);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (level.isClientSide()) return;
        ElectricNetwork.forget(level, from);
        if (level.getBlockEntity(pos) instanceof SupportBlockEntity support) support.refreshElectricLinks();
    }

    /** 拆掉支架：瓷瓶和接着的线都落在这里。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) {
            LineData data = LineData.get(server);
            LineSupport support = data.support(pos);
            if (support != null) {
                for (LineSpan span : support.spans()) SupportBlockEntity.salvage(span).forEach(stack -> popResource(server, pos, stack));
                popResource(server, pos, SupportBlockEntity.insulators(support));
                data.remove(support);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
