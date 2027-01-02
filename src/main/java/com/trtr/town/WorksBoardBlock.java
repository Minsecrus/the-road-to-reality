package com.trtr.town;

import com.trtr.life.FacingBlock;
import com.trtr.settler.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/**
 * 工程牌（{@link WorksBoardBlockEntity}）：拿测绘图右键挂上一期，潜行空手摘下最后一期，空白的测绘图右键是“照现在的样子重画”；
 * 拿着缺的料右键，直接交进仓库；空手看每一期的进度。
 */
public class WorksBoardBlock extends FacingBlock implements EntityBlock {
    public WorksBoardBlock(Properties properties) {
        super(properties, Shapes.or(box(1, 0, 7, 3, 16, 9), box(13, 0, 7, 15, 16, 9), box(0, 3, 6.5, 16, 16, 7.5)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorksBoardBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, now, entity) -> {
            if (entity instanceof WorksBoardBlockEntity board) WorksBoardBlockEntity.tick(world, pos, now, board);
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel server && placer instanceof Player player && level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board) board.standFor(server, player);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(TownModule.DRAWING.get())) {
            if (level instanceof ServerLevel server) player.displayClientMessage(board.allows(server, player, stack) ? board.hang(stack) : Component.translatable("message.trtr.works.not_yours"), true);
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (level.isClientSide()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        int wanted = Math.min(stack.getCount(), board.lacks(stack));
        Settlement owner = wanted <= 0 ? null : board.owner((ServerLevel) level);
        if (owner == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        ItemStack given = stack.split(wanted), rest = owner.storeNear((ServerLevel) level, pos).insert(given);
        int taken = wanted - rest.getCount();
        if (!rest.isEmpty()) com.trtr.haulage.Carried.give(player, rest);
        player.displayClientMessage(Component.translatable("message.trtr.works.given", given.getHoverName(), taken), true);
        board.look();
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board)) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            if (!board.allows((ServerLevel) level, player, ItemStack.EMPTY)) {
                player.displayClientMessage(Component.translatable("message.trtr.works.not_yours"), true);
                return InteractionResult.CONSUME;
            }
            Component taken = board.takeDown();
            player.displayClientMessage(taken == null ? Component.translatable("message.trtr.works.empty") : Component.translatable("message.trtr.works.taken", taken), true);
        } else {
            board.tell(player);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof ServerLevel server && !now.is(this) && level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board && board.owner(server) instanceof Settlement owner) {
            owner.stockroom().want(pos, null, java.util.List.of()); // nobody builds here any more
        }
        super.onRemove(state, level, pos, now, moved);
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board ? board.signal() : 0;
    }
}
