package com.trtr.block;

import com.trtr.TRTRItems;
import com.trtr.power.PowerModule;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 皮风箱（docs/012）：风嘴朝向炉子，空手或拿着东西右键都是压一下。装上踏板，人站上去就一下接一下地踩，两手空着干别的。
 * 空手潜行右键原地转向。
 */
public class BellowsBlock extends Block implements Bellows {
    public static final BooleanProperty TREADLE = BooleanProperty.create("treadle");
    /** 上板在风嘴一头铰接，往后翘起。 */
    private static final FacingShapes SHAPE = FacingShapes.of(Shapes.or(Block.box(2, 0, 2, 14, 5, 16),
            Block.box(2, 5, 6, 14, 8, 16), Block.box(2, 8, 11, 14, 10, 16), Block.box(5, 1, 0, 11, 5, 2)));
    /** 装了踏板：脚踩的那块板取皮囊半瘪时的高度，一步就迈得上去。板随皮囊起落，碰撞箱不动，人不会被顶来顶去。 */
    private static final FacingShapes TREADLE_SHAPE = FacingShapes.of(Shapes.or(Block.box(2, 0, 2, 14, 5, 16),
            Block.box(1, 5, 4, 15, 7, 16), Block.box(5, 1, 0, 11, 5, 2)));

    public BellowsBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(BAG, Bag.FULL)
                .setValue(JOINED, false).setValue(TREADLE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BAG, JOINED, TREADLE);
    }

    /** 手一压就到底，松手就鼓起来；踩着踏板是一口长气。 */
    @Override
    public int beat(BlockState state, Bag bag) {
        if (state.getValue(TREADLE)) return STROKE_TICKS / Bag.values().length;
        return switch (bag) {
            case SINKING -> 3;
            case FLAT -> 6;
            case FILLING -> 5;
            case FULL -> 0;
        };
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return placed(defaultBlockState(), context);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(TREADLE) ? TREADLE_SHAPE : SHAPE).get(state.getValue(FACING));
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return side == state.getValue(FACING) ? reconnected(state, level, pos) : state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState before, boolean moved) {
        super.onPlace(state, level, pos, before, moved);
        Bellows.settle(state, level, pos, before);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Bellows.breathe(state, level, pos);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        boolean beam = stack.is(PowerModule.BELLOWS_BEAM.get());
        if (!beam && !(stack.is(TRTRItems.BELLOWS_TREADLE.get()) && !state.getValue(TREADLE))) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            Bellows.refit(level, pos, state, beam ? PowerModule.POWERED_BELLOWS.get().defaultBlockState() : state.setValue(TREADLE, true),
                    player, stack, state.getValue(TREADLE) ? new ItemStack(TRTRItems.BELLOWS_TREADLE.get()) : ItemStack.EMPTY);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty()) {
            Bellows.turn(level, pos, state);
        } else {
            Bellows.stroke(server, pos, player, MechanicalPower.BELLOWS_HAND_EXHAUSTION);
        }
        return InteractionResult.CONSUME;
    }

    /** 站在踏板上的人每刻都会走到这里；皮囊鼓回来就踩下一脚。 */
    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (level instanceof ServerLevel server && state.getValue(TREADLE) && entity instanceof Player player && !player.isSpectator()
                && !server.getBlockTicks().hasScheduledTick(pos, this)) {
            Bellows.stroke(server, pos, player, MechanicalPower.BELLOWS_TREADLE_EXHAUSTION);
        }
        super.stepOn(level, pos, state, entity);
    }
}
