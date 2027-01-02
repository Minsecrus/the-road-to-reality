package com.trtr.lime;

import com.trtr.block.FacingShapes;
import java.util.function.Supplier;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 以 {@link FurnaceBlockEntity} 为内核的炉窑方块：窑膛（自由砌筑窑的核心）、玻璃窑口、退火窑共用。
 * 右键加燃料、火把点火、其余物品交给方块实体；空手打开界面（有界面的，见 {@link FurnaceStation#open}）或者取出成品。
 */
public class FurnaceCoreBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Supplier<? extends BlockEntityType<? extends FurnaceBlockEntity>> type;
    private final FacingShapes shape;

    public FurnaceCoreBlock(Properties properties, Supplier<? extends BlockEntityType<? extends FurnaceBlockEntity>> type) {
        this(properties, Shapes.block(), type);
    }

    /** north：朝北时的轮廓；不是整格的要在 properties 里加 noOcclusion。 */
    public FurnaceCoreBlock(Properties properties, VoxelShape north,
            Supplier<? extends BlockEntityType<? extends FurnaceBlockEntity>> type) {
        super(properties);
        this.type = type;
        this.shape = FacingShapes.of(north);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, com.trtr.block.FireGlow.GLOW);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** 整格砖墙上挖出一个炉口：正面从左数 x0 到 x1、从下数 y0 到 y1、深 depth 像素（正面对称的炉口左右不分）。 */
    public static VoxelShape mouth(double x0, double y0, double x1, double y1, double depth) {
        return Shapes.join(Shapes.block(), Block.box(x0, y0, 0, x1, y1, depth), BooleanOp.ONLY_FIRST);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> actual) {
        if (level.isClientSide() || actual != type.get()) {
            return null;
        }
        return (world, pos, current, entity) -> FurnaceBlockEntity.serverTick(world, pos, current, (FurnaceBlockEntity) entity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(pos) instanceof FurnaceBlockEntity furnace) || !(furnace instanceof FurnaceStation station)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean torch = FirewoodStackBlock.isTorch(stack);
        boolean other = station.accepts(stack);
        // A piece of charcoal the device wants as charge would be ambiguous; fuel wins, as in the pottery kiln.
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(stack);
        net.minecraft.network.chat.Component refusal = fuel == null && !torch ? station.refusal(stack) : null;
        if (refusal != null) {
            if (!level.isClientSide()) player.displayClientMessage(refusal, true);
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (fuel == null && !torch && !other) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (fuel != null) {
            if (furnace.addFuel(fuel)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
            }
        } else if (torch) {
            if (furnace.ignite()) {
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else if (station.useItem(stack, player, hand)) {
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 0.8F);
        }
        player.displayClientMessage(station.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof FurnaceStation station) {
            if (!player.isShiftKeyDown() && station.open(player)) return InteractionResult.CONSUME;
            station.useEmpty(player);
            player.displayClientMessage(station.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FurnaceStation station) {
            station.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        Direction facing = state.getValue(FACING);
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.52 + (random.nextDouble() - 0.5) * 0.4 * Math.abs(facing.getStepZ());
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.52 + (random.nextDouble() - 0.5) * 0.4 * Math.abs(facing.getStepX());
        level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.3 + random.nextDouble() * 0.2, z, 0, 0, 0);
        if (random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.8F, 1.0F, false);
        }
    }
}
