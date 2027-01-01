package com.trtr.storage;

import com.trtr.haulage.Carried;
import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 简易置物架（docs/053）：几根木棍绑的架子，三层，每层三格，放着什么看得见。对着哪一格右键就往哪一格放、从哪一格拿；
 * 潜行右键打开来看件数。工人和旁边的工作台都从上面取料（{@link Nearby}）。
 */
public class ShelfBlock extends FacingBlock implements EntityBlock {
    public static final int ROWS = 3, COLUMNS = 3, SLOTS = ROWS * COLUMNS;

    public ShelfBlock(Properties properties) {
        super(properties, box(0, 0, 8, 16, 16, 16));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ShelfBlockEntity(pos, state);
    }

    /** 点在正面哪一格；点的不是正面是 -1。第 0 格在左上。 */
    public static int slot(BlockState state, BlockHitResult hit) {
        Direction facing = state.getValue(FACING);
        if (hit.getDirection() != facing) return -1;
        Vec3 at = hit.getLocation().subtract(Vec3.atLowerCornerOf(hit.getBlockPos()));
        double across = switch (facing) { // from the left, as one looks at it
            case NORTH -> 1 - at.x;
            case SOUTH -> at.x;
            case WEST -> at.z;
            default -> 1 - at.z;
        };
        int column = Math.clamp((int) (across * COLUMNS), 0, COLUMNS - 1), row = Math.clamp((int) ((1 - at.y) * ROWS), 0, ROWS - 1);
        return row * COLUMNS + column;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        int slot = slot(state, hit);
        if (slot < 0 || held.isEmpty() || !(level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        ItemStack there = shelf.getItem(slot);
        int room = there.isEmpty() ? held.getMaxStackSize() : ItemStack.isSameItemSameComponents(there, held) ? held.getMaxStackSize() - there.getCount() : 0;
        if (room <= 0) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; // something else lies there: take it down
        if (!level.isClientSide()) {
            int moved = Math.min(room, held.getCount());
            shelf.setItem(slot, held.copyWithCount(there.getCount() + moved));
            if (!player.hasInfiniteMaterials()) held.shrink(moved);
            say(level, pos, player, shelf.getItem(slot));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ShelfBlockEntity shelf)) return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) {
            if (!level.isClientSide()) player.openMenu(shelf);
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        int slot = slot(state, hit);
        if (slot < 0 || shelf.getItem(slot).isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            ItemStack taken = shelf.removeItemNoUpdate(slot);
            shelf.setChanged();
            say(level, pos, player, taken);
            Carried.give(player, taken);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static void say(Level level, BlockPos pos, Player player, ItemStack stack) {
        player.displayClientMessage(Component.translatable("tooltip.trtr.tote.line", stack.getHoverName(), stack.getCount()), true);
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.7F, 0.9F);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        Containers.dropContentsOnDestroy(state, newState, level, pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
