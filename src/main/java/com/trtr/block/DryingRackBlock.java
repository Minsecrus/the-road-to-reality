package com.trtr.block;

import com.trtr.TRTRItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** M0 abstracts hide finishing to scraping and drying. Chemical tanning belongs to later milestones. */
public class DryingRackBlock extends Block implements com.trtr.interaction.WorkSpots.Source {
    public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 3);
    public static final int DRYING_STEP_TICKS = 300;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape FRAME = Shapes.or(
            Block.box(1, 0, 7, 3, 16, 9), Block.box(13, 0, 7, 15, 16, 9),
            Block.box(0, 1, 6, 16, 3, 9), Block.box(0, 13, 6, 16, 15, 9));
    private static final FacingShapes SHAPE = FacingShapes.of(FRAME);
    private static final VoxelShape SHEET = Block.box(3, 2, 7, 13, 14, 8);
    private static final FacingShapes HIDE = FacingShapes.of(SHEET);
    private static final FacingShapes LOADED_SHAPE = FacingShapes.of(Shapes.or(FRAME, SHEET));

    public DryingRackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STAGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STAGE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(STAGE) == 0 ? SHAPE : LOADED_SHAPE).get(state.getValue(FACING));
    }

    /** 拿着刮净的皮，空架子上能挂皮的地方亮；晾好了空手来，那张皮亮。 */
    @Override
    public VoxelShape workSpot(BlockState state, Level level, BlockPos pos, Player player, @org.jetbrains.annotations.Nullable net.minecraft.world.phys.Vec3 aim) {
        int stage = state.getValue(STAGE);
        ItemStack held = player.getMainHandItem();
        boolean ready = stage == 0 ? held.is(TRTRItems.SCRAPED_HIDE.get()) || player.getOffhandItem().is(TRTRItems.SCRAPED_HIDE.get())
                : stage == 3 && held.isEmpty();
        return ready ? HIDE.get(state.getValue(FACING)) : null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        int stage = state.getValue(STAGE);
        if (stage == 3) {
            if (!level.isClientSide()) {
                level.setBlock(pos, state.setValue(STAGE, 0), 3);
                if (!player.getInventory().add(new ItemStack(Items.LEATHER))) {
                    player.drop(new ItemStack(Items.LEATHER), false);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (stage == 0 && stack.is(TRTRItems.SCRAPED_HIDE.get())) {
            if (!level.isClientSide()) {
                stack.consume(1, player);
                level.setBlock(pos, state.setValue(STAGE, 1), 3);
                level.scheduleTick(pos, this, step(level, pos, DRYING_STEP_TICKS));
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(STAGE) == 3) {
            return useItemOn(ItemStack.EMPTY, state, level, pos, player, InteractionHand.MAIN_HAND, hit).result();
        }
        return InteractionResult.PASS;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int stage = state.getValue(STAGE);
        if (stage > 0 && stage < 3) {
            boolean wet = wet(level, pos);
            if (!wet) {
                stage++;
                level.setBlock(pos, state.setValue(STAGE, stage), 3);
            }
            if (stage < 3) {
                level.scheduleTick(pos, this, wet ? DRYING_STEP_TICKS : step(level, pos, DRYING_STEP_TICKS));
            }
        }
    }

    /** 淋着雨、泡在水里，什么也晾不干。 */
    public static boolean wet(ServerLevel level, BlockPos pos) {
        return level.isRainingAt(pos.above()) || !level.getFluidState(pos).isEmpty();
    }

    /** 平原平均的天气里要 ticks 刻的一步，照这里此刻的冷热、干湿要多少刻。再潮也隔半天看一次，天气会变。 */
    public static int step(Level level, BlockPos pos, int ticks) {
        return (int) Math.min(12000, Math.ceil(ticks / Math.max(1e-3, com.trtr.fluid.Atmosphere.dryingPower(level, pos))));
    }
}
