package com.trtr.heat;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.Looks;
import com.trtr.process.CharcoalHeap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 固定砖炭窑（docs/055 第 47 条）：砖砌穹顶，正面带可开合窑门，顶留烟眼。
 * 装入木柴/原木（至多 16 份）和空陶罐（至多 4 只），火把点火，空手右键关紧窑门闷烧，
 * 烧完空手右键开窑取炭和木焦油，窑体原地反复使用。未点火时潜行空手点侧面可原地转向。
 */
public class CharcoalKilnBlock extends Block implements EntityBlock, Looks.Source {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public static final BooleanProperty LOADED = BooleanProperty.create("loaded");

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(0, 0, 0, 16, 11, 16),
            Block.box(1, 11, 1, 15, 14, 15),
            Block.box(3, 14, 3, 13, 16, 13));

    public CharcoalKilnBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LIT, false).setValue(OPEN, true).setValue(LOADED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, OPEN, LOADED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        if (!(entity instanceof CharcoalKilnBlockEntity kiln)) return state;
        return state.setValue(LIT, kiln.burning()).setValue(LOADED, kiln.hasLoad());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CharcoalKilnBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof CharcoalKilnBlockEntity kiln)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (FirewoodStackBlock.isTorch(stack) && !kiln.burning()) {
            if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
            if (!kiln.ignite()) {
                player.displayClientMessage(Component.translatable("message.trtr.charcoal_kiln.needs_wood",
                        CharcoalKilnBlockEntity.WOOD_PER_BATCH), true);
            } else {
                player.displayClientMessage(kiln.status(), true);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (!kiln.burning() && !kiln.hasProduct()) {
            if (level.isClientSide()) {
                if (stack.is(com.trtr.TRTRItems.FIREWOOD.get()) || stack.is(HeatModule.GREEN_FIREWOOD.get())
                        || stack.is(com.trtr.TRTRItems.FIREWOOD_STACK.get()) || stack.is(net.minecraft.tags.ItemTags.LOGS)
                        || stack.is(com.trtr.bronze.BronzeModule.JAR.get())) {
                    return ItemInteractionResult.SUCCESS;
                }
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (kiln.loadWood(stack, player) > 0) {
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F);
                player.displayClientMessage(kiln.status(), true);
                return ItemInteractionResult.CONSUME;
            }
            if (kiln.loadJar(stack, player)) {
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F);
                player.displayClientMessage(kiln.status(), true);
                return ItemInteractionResult.CONSUME;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof CharcoalKilnBlockEntity kiln)) return InteractionResult.CONSUME;
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        // 潜行空手点非正面：未点火时原地转向（docs/055 第 35 条）。
        if (player.isShiftKeyDown() && hit.getDirection().getAxis().isHorizontal() && hit.getDirection() != state.getValue(FACING)) {
            if (state.getValue(LIT)) {
                player.displayClientMessage(Component.translatable("message.trtr.cannot_turn_lit"), true);
                return InteractionResult.CONSUME;
            }
            level.setBlock(pos, state.setValue(FACING, state.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
            return InteractionResult.CONSUME;
        }
        // 烧完直接取炭和焦油，并打开窑门。
        if (kiln.hasProduct()) {
            kiln.unloadProducts(player);
            if (!state.getValue(OPEN)) {
                level.setBlock(pos, state.setValue(OPEN, true).setValue(LOADED, false), Block.UPDATE_ALL);
            }
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5F, 1.0F);
            player.displayClientMessage(kiln.status(), true);
            return InteractionResult.CONSUME;
        }
        // 未点火且潜行空手点正面：退回装入的生柴和空罐。
        if (player.isShiftKeyDown() && !kiln.burning() && kiln.unloadRaw(player)) {
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.5F, 1.0F);
            player.displayClientMessage(kiln.status(), true);
            return InteractionResult.CONSUME;
        }
        // 其余情况：开关窑门。
        BlockState toggled = state.cycle(OPEN);
        level.setBlock(pos, toggled, Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, toggled.getValue(OPEN) ? 1.1F : 0.8F);
        player.displayClientMessage(kiln.status(), true);
        return InteractionResult.CONSUME;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT) || !(level.getBlockEntity(pos) instanceof CharcoalKilnBlockEntity kiln)) return;
        if (!kiln.burnStep(state.getValue(OPEN))) {
            level.scheduleTick(pos, this, CharcoalHeap.STEP_TICKS);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CharcoalKilnBlockEntity kiln) {
            kiln.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) return;
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                    pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0, 0.04, 0);
        }
        if (state.getValue(OPEN)) {
            Direction facing = state.getValue(FACING);
            double x = pos.getX() + 0.5 + facing.getStepX() * 0.54;
            double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.54;
            level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.3, z, 0, 0, 0);
        }
        if (random.nextInt(10) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.45F, 0.85F, false);
        }
    }
}
