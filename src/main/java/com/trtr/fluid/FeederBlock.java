package com.trtr.fluid;

import com.trtr.haulage.Carried;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 给料机（docs/018 自动化执行器：料钟、给料机"投一批料"）。装一摞料（右键装入，空手取出，也接漏斗）；
 * 红石上升沿往 FACING 那一面的设备投一件（设备的料口即漏斗口 {@code ItemPort}）。
 */
public class FeederBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;

    /** 朝北（料槽口）的外形：底座、料槽、料斗、背后的推杆和拨杆。 */
    private static final com.trtr.block.FacingShapes SHAPES = com.trtr.block.FacingShapes.of(net.minecraft.world.phys.shapes.Shapes.or(
            box(1, 0, 1, 15, 1.5, 15), box(4, 1.5, 0, 12, 6, 12), box(4, 6, 3, 12, 8, 11), box(3, 8, 2, 13, 10, 12),
            box(2, 10, 1, 14, 13, 13), box(6.5, 2.75, 12, 9.75, 11, 16)));

    public FeederBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(TRIGGERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TRIGGERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (level.isClientSide()) return;
        boolean powered = level.hasNeighborSignal(pos);
        if (powered && !state.getValue(TRIGGERED)) {
            if (level.getBlockEntity(pos) instanceof Entity feeder) feeder.feed(state.getValue(FACING));
            level.setBlock(pos, state.setValue(TRIGGERED, true), Block.UPDATE_CLIENTS);
        } else if (!powered && state.getValue(TRIGGERED)) {
            level.setBlock(pos, state.setValue(TRIGGERED, false), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof Entity feeder)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        ItemStack rest = feeder.buffer.insertItem(0, stack.copy(), false);
        stack.setCount(rest.getCount());
        player.displayClientMessage(Component.translatable("message.trtr.feeder", feeder.buffer.getStackInSlot(0).getDisplayName()), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof Entity feeder) {
            ItemStack held = feeder.buffer.extractItem(0, 64, false);
            if (!held.isEmpty()) {
                Carried.give(player, held);
            }
            player.displayClientMessage(Component.translatable("message.trtr.feeder", feeder.buffer.getStackInSlot(0).getDisplayName()), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Entity feeder) {
            ItemStack held = feeder.buffer.extractItem(0, 64, false);
            if (!held.isEmpty()) popResource(level, pos, held);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 方块实体：一格缓冲。 */
    public static final class Entity extends BlockEntity {
        final ItemStackHandler buffer = new ItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };

        public Entity(BlockPos pos, BlockState state) {
            super(FluidModule.FEEDER_ENTITY.get(), pos, state);
        }

        public ItemStackHandler buffer() {
            return buffer;
        }

        /** 投一件进面前的设备。 */
        public void feed(Direction facing) {
            if (level == null) return;
            ItemStack one = buffer.extractItem(0, 1, true);
            if (one.isEmpty()) return;
            BlockPos target = worldPosition.relative(facing);
            if (!level.isLoaded(target)) return;
            IItemHandler port = level.getCapability(Capabilities.ItemHandler.BLOCK, target, facing.getOpposite());
            if (port == null) {
                // 前面是空地：散料倒成堆
                if (level instanceof net.minecraft.server.level.ServerLevel server && com.trtr.stockpile.Piles.tip(server, target, one)) {
                    buffer.extractItem(0, 1, false);
                    level.playSound(null, worldPosition, SoundEvents.DISPENSER_DISPENSE, SoundSource.BLOCKS, 0.4F, 1.0F);
                }
                return;
            }
            ItemStack rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(port, one, false);
            if (rest.isEmpty()) {
                buffer.extractItem(0, 1, false);
                level.playSound(null, worldPosition, SoundEvents.DISPENSER_DISPENSE, SoundSource.BLOCKS, 0.4F, 1.0F);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("buffer", buffer.serializeNBT(registries));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            if (tag.contains("buffer", Tag.TAG_COMPOUND)) buffer.deserializeNBT(registries, tag.getCompound("buffer"));
        }
    }
}
