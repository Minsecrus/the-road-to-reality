package com.trtr.chemworks;

import java.util.function.Supplier;

import com.trtr.lime.FurnaceStation;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 化工设备的通用方块：方块实体是一座 {@link FurnaceStation}（右键投料、空手取出），
 * 每秒步进一次。铅室、转化器、碳化塔、漂白粉室、硝田、钟罩共用。
 */
public class DeviceBlock extends Block implements EntityBlock {
    /** 每秒步进一次的方块实体。 */
    public interface Steppable {
        void stepSecond();
    }

    public static final int STEP_TICKS = 20;
    public static final double CAMPFIRE_K = 900;
    public static final double FURNACE_K = 1100;

    /** pos 正下方的火的温度；没有火返回 NaN（与 VesselBlockEntity.heatSourceK 同一约定）。 */
    public static double heatBelowK(Level level, BlockPos pos) {
        BlockPos below = pos.below();
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(below);
        if (level.getBlockEntity(below) instanceof com.trtr.block.entity.SmallFurnaceBlockEntity small) {
            return small.isLit() ? small.temperature() : Double.NaN;
        }
        if (level.getBlockEntity(below) instanceof com.trtr.block.entity.ThermalBlockEntity thermal) {
            return thermal.isLit() ? thermal.temperature() : Double.NaN;
        }
        if (state.is(net.minecraft.tags.BlockTags.FIRE) || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) {
            return CAMPFIRE_K;
        }
        if (state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) {
            return state.is(net.minecraft.tags.BlockTags.CAMPFIRES) ? CAMPFIRE_K : FURNACE_K;
        }
        return Double.NaN;
    }

    private final Supplier<? extends BlockEntityType<?>> type;
    private final VoxelShape shape;

    public DeviceBlock(Properties properties, Supplier<? extends BlockEntityType<?>> type, VoxelShape shape) {
        super(properties);
        this.type = type;
        this.shape = shape;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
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
        return (world, pos, current, entity) -> {
            if (entity instanceof Steppable steppable && Math.floorMod(world.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
                com.trtr.integration.ReactionWatch.step(entity, steppable::stepSecond);
            }
        };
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
        if (!(level.getBlockEntity(pos) instanceof FurnaceStation station) || !station.accepts(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (station.useItem(stack, player, hand)) {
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

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（docs/033，见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
