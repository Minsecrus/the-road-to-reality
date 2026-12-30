package com.trtr.rockbreak;

import com.mojang.serialization.MapCodec;
import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 碎石堆（docs/007 ②、docs/019）：1～8 层，有重力，落在别的碎石堆上会并进去。
 * 不能一键拾取：铲一次装走一层，徒手也行但慢四倍；直接挖也只挖掉一层。
 */
public class RubbleBlock extends FallingBlock {
    public static final MapCodec<RubbleBlock> CODEC = simpleCodec(RubbleBlock::new);
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final int MAX_LAYERS = 8;
    /** 徒手每次捡起一层的机会：慢四倍。 */
    public static final float BARE_HAND_CHANCE = 0.25F;

    private static final VoxelShape[] SHAPES = new VoxelShape[MAX_LAYERS + 1];
    static {
        for (int layers = 0; layers <= MAX_LAYERS; layers++) {
            SHAPES[layers] = Block.box(0, 0, 0, 16, Math.max(1, layers * 2), 16);
        }
    }

    public RubbleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
    }

    @Override
    protected MapCodec<? extends FallingBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS);
    }

    public BlockState withLayers(int layers) {
        return defaultBlockState().setValue(LAYERS, Math.max(1, Math.min(MAX_LAYERS, layers)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return type == PathComputationType.LAND && state.getValue(LAYERS) < 5;
    }

    @Override
    public int getDustColor(BlockState state, BlockGetter level, BlockPos pos) {
        return 0x7F7F7F;
    }

    // ---- 堆叠

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (state.getValue(LAYERS) >= MAX_LAYERS) return false;
        ItemStack held = context.getItemInHand();
        if (held.is(asItem())) {
            return !context.replacingClickedOnBlock() || context.getClickedFace() == Direction.UP;
        }
        // A falling pile lands with an empty-handed directional context: let it merge instead of popping off as items.
        return held.isEmpty() && context instanceof DirectionalPlaceContext;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        return existing.is(this) ? withLayers(existing.getValue(LAYERS) + 1) : defaultBlockState();
    }

    @Override
    public void onLand(Level level, BlockPos pos, BlockState state, BlockState replaced, FallingBlockEntity entity) {
        if (!replaced.is(this)) return;
        int total = state.getValue(LAYERS) + replaced.getValue(LAYERS);
        level.setBlock(pos, withLayers(total), 3);
        int overflow = total - MAX_LAYERS;
        if (overflow <= 0) return;
        BlockPos above = pos.above();
        BlockState aboveState = level.getBlockState(above);
        if (aboveState.isAir()) {
            level.setBlock(above, withLayers(overflow), 3);
        } else if (aboveState.is(this) && aboveState.getValue(LAYERS) + overflow <= MAX_LAYERS) {
            level.setBlock(above, withLayers(aboveState.getValue(LAYERS) + overflow), 3);
        } else {
            Block.popResource(level, above, new ItemStack(TRTRItems.LOOSE_STONE.get(), overflow));
        }
    }

    // ---- 堆角（docs/007）：落定之后，比旁边高出 6 层以上就往最低的一侧滑一层

    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        super.tick(state, level, pos, random);
        if (level.getBlockState(pos) == state) slump(level, pos, state);
    }

    private void slump(net.minecraft.server.level.ServerLevel level, BlockPos pos, BlockState state) {
        if (level.getBlockState(pos.above()).is(this)) return;
        int layers = state.getValue(LAYERS);
        BlockPos lowest = null;
        int lowestLayers = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = pos.relative(side);
            if (!level.isLoaded(beside)) continue;
            BlockState there = level.getBlockState(beside);
            int has;
            if (there.is(this)) {
                has = there.getValue(LAYERS);
            } else if (there.isAir() || (there.canBeReplaced() && there.getFluidState().isEmpty())) {
                has = 0;
            } else {
                continue;
            }
            if (com.trtr.process.RoofStability.rubbleSlumps(layers, has) && (lowest == null || has < lowestLayers)) {
                lowest = beside;
                lowestLayers = has;
            }
        }
        if (lowest == null) return;
        removeLayer(level, pos, state);
        level.setBlock(lowest, withLayers(lowestLayers + 1), 3);
    }

    // ---- 装运

    /** 取走一层。 */
    public static void removeLayer(Level level, BlockPos pos, BlockState state) {
        int layers = state.getValue(LAYERS);
        if (layers <= 1) {
            level.removeBlock(pos, false);
        } else {
            level.setBlock(pos, state.setValue(LAYERS, layers - 1), 3);
        }
    }

    public static boolean isShovel(ItemStack stack) {
        return stack.is(ItemTags.SHOVELS) || stack.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DIG);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!isShovel(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            removeLayer(level, pos, state);
            KnappingMenu.give(player, new ItemStack(TRTRItems.LOOSE_STONE.get()));
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            level.playSound(null, pos, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.8F, 0.9F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            level.playSound(null, pos, SoundEvents.GRAVEL_HIT, SoundSource.BLOCKS, 0.6F, 1.0F);
            if (level.getRandom().nextFloat() < BARE_HAND_CHANCE) {
                removeLayer(level, pos, state);
                KnappingMenu.give(player, new ItemStack(TRTRItems.LOOSE_STONE.get()));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
            FluidState fluid) {
        int layers = state.getValue(LAYERS);
        if (layers <= 1 || player.isCreative()) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        // Digging takes one layer off the top; the rest of the pile stays.
        level.setBlock(pos, state.setValue(LAYERS, layers - 1), level.isClientSide() ? 11 : 3);
        if (!level.isClientSide() && willHarvest) {
            Block.popResource(level, pos, new ItemStack(TRTRItems.LOOSE_STONE.get()));
        }
        return false;
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（docs/033，见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
