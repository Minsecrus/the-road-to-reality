package com.trtr.grid;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 电杆、铁塔的一节身子，一节一节往上接。站在地上就能干完活：拿着杆身或横担右键任意一节，接到顶上；
 * 别的操作（装瓷瓶、放线、看状态）都转给顶上的横担。最下面一节断了，上面的全倒。
 */
public class MastBlock extends Block {
    /** 立在地上的那一节。 */
    public static final BooleanProperty FOOT = BooleanProperty.create("foot");

    private final Supplier<? extends Block> head;
    private final VoxelShape shape;

    public MastBlock(Properties properties, VoxelShape shape, Supplier<? extends Block> head) {
        super(properties);
        this.shape = shape;
        this.head = head;
        registerDefaultState(defaultBlockState().setValue(FOOT, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FOOT);
    }

    boolean carries(Block top) {
        return top == head.get();
    }

    /** 这根杆子上面第一个不是杆身的位置。 */
    BlockPos top(BlockGetter level, BlockPos pos) {
        BlockPos.MutableBlockPos at = pos.mutable();
        while (level.getBlockState(at).is(this)) at.move(Direction.UP);
        return at.immutable();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FOOT, !context.getLevel().getBlockState(context.getClickedPos().below()).is(this));
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.is(this) || below.isFaceSturdy(level, pos.below(), Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (side != Direction.DOWN) return super.updateShape(state, side, neighbour, level, pos, neighbourPos);
        return state.canSurvive(level, pos) ? state.setValue(FOOT, !neighbour.is(this)) : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        BlockPos top = top(level, pos);
        if (stack.is(asItem()) || stack.is(head.get().asItem())) {
            if (!level.getBlockState(top).canBeReplaced()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            BlockHitResult up = new BlockHitResult(Vec3.atBottomCenterOf(top), Direction.UP, top.below(), false);
            InteractionResult placed = stack.useOn(new UseOnContext(level, player, hand, stack, up));
            return placed.consumesAction() ? ItemInteractionResult.sidedSuccess(level.isClientSide()) : ItemInteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(top) instanceof SupportBlockEntity support) || !support.wants(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) support.use(player, hand, stack);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !(level.getBlockEntity(top(level, pos)) instanceof SupportBlockEntity support)) return InteractionResult.PASS;
        if (!level.isClientSide()) support.useEmpty(player);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
