package com.trtr.block;

import com.trtr.TRTRBlocks;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 柴堆（docs/012）：火把点燃，六面盖住闷烧两分钟成炭。每 15 秒一步；
 * 每个没盖住的面多漏进一份氧气，烧掉等量的炭。
 */
public class FirewoodStackBlock extends Block implements EntityBlock, Looks.Source {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** 木柴横放的方向：两端露出断面。 */
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** 点着以后闷到了哪一段：0 刚烧起来，木纹还在；1 一半成了炭，裂开炭纹；2 全成了炭，上面落了灰。没点着时是 0。 */
    public static final IntegerProperty CHAR = IntegerProperty.create("char", 0, 2);

    public FirewoodStackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(LIT, false).setValue(CHAR, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, LIT, CHAR);
    }

    /** 与烟色同一套分段（{@link SensoryCues#heapSmoke}）：白烟、黄烟、青烟。 */
    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        if (!(entity instanceof FirewoodStackBlockEntity stack) || !state.getValue(LIT)) return state.setValue(CHAR, 0);
        return state.setValue(CHAR, switch (SensoryCues.heapSmoke(stack.steps(), CharcoalHeap.STEPS)) {
            case WHITE_LIGHT -> 0;
            case YELLOW -> 1;
            default -> 2;
        });
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FirewoodStackBlockEntity(pos, state);
    }

    /** 柴堆没烧完就被挖开：脚下的陶罐原样掉出来。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FirewoodStackBlockEntity heap && heap.hasJar()) {
            Block.popResource(level, pos, new ItemStack(com.trtr.bronze.BronzeModule.JAR.get()));
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    public static boolean isTorch(ItemStack stack) {
        return stack.is(Items.TORCH) || stack.is(Items.SOUL_TORCH);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        // 空陶罐埋在柴堆脚下接焦油（docs/012 陶罐）：封得严（出满三块炭）的一窑流出一罐木焦油，否则罐子原样还回来。
        if (stack.is(com.trtr.bronze.BronzeModule.JAR.get()) && com.trtr.bronze.JarItem.water(stack) == 0
                && !stack.has(com.trtr.fluid.FluidModule.FLUID.get())
                && level.getBlockEntity(pos) instanceof FirewoodStackBlockEntity heap && !heap.hasJar()) {
            if (!level.isClientSide()) {
                heap.setJar(true);
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (!isTorch(stack) || state.getValue(LIT)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            ignite(level, pos, state);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    public static void ignite(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.setValue(LIT, true), 3);
        level.scheduleTick(pos, state.getBlock(), CharcoalHeap.STEP_TICKS);
        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 0.9F);
    }

    /** 这个面是否被盖住：相邻是柴堆、炭堆，或不可燃的完整面。 */
    public static boolean covered(Level level, BlockPos pos, Direction side) {
        BlockPos neighborPos = pos.relative(side);
        BlockState neighbor = level.getBlockState(neighborPos);
        if (neighbor.getBlock() instanceof FirewoodStackBlock || neighbor.getBlock() instanceof CharcoalHeapBlock) {
            return true;
        }
        return neighbor.isFaceSturdy(level, neighborPos, side.getOpposite())
                && !neighbor.isFlammable(level, neighborPos, side.getOpposite());
    }

    public static int openFaces(Level level, BlockPos pos) {
        int open = 0;
        for (Direction side : Direction.values()) {
            if (!covered(level, pos, side)) {
                open++;
            }
        }
        return open;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT) || !(level.getBlockEntity(pos) instanceof FirewoodStackBlockEntity stack)) {
            return;
        }
        for (Direction side : Direction.values()) {
            BlockPos neighborPos = pos.relative(side);
            BlockState neighbor = level.getBlockState(neighborPos);
            if (neighbor.getBlock() instanceof FirewoodStackBlock && !neighbor.getValue(LIT)) {
                ignite(level, neighborPos, neighbor);
            }
        }
        if (!stack.burn(openFaces(level, pos))) {
            level.scheduleTick(pos, this, CharcoalHeap.STEP_TICKS);
            return;
        }
        int pieces = stack.finish();
        if (stack.hasJar()) {
            Block.popResource(level, pos, new ItemStack(pieces >= CharcoalHeap.TAR_MIN_PIECES
                    ? com.trtr.bronze.BronzeModule.WOOD_TAR.get() : com.trtr.bronze.BronzeModule.JAR.get()));
            stack.setJar(false);
        }
        level.setBlock(pos, pieces > 0
                ? TRTRBlocks.CHARCOAL_HEAP.get().defaultBlockState().setValue(CharcoalHeapBlock.COUNT, Math.min(3, pieces)).setValue(Looks.HOT, true)
                : Blocks.AIR.defaultBlockState(), 3);
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 0.8F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5,
                pieces > 0 ? 4 : 12, 0.3, 0.2, 0.3, 0.01);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        // Smoke shows through whatever face is still open: the cue to keep covering.
        for (Direction side : Direction.values()) {
            if (random.nextInt(3) == 0 && !covered(level, pos, side)) {
                level.addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, true,
                        pos.getX() + 0.5 + side.getStepX() * 0.6, pos.getY() + 0.5 + side.getStepY() * 0.6,
                        pos.getZ() + 0.5 + side.getStepZ() * 0.6, 0, 0.05, 0);
            }
        }
        if (random.nextInt(10) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.4F, 0.8F, false);
        }
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
