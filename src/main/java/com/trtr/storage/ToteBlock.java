package com.trtr.storage;

import java.util.Optional;
import java.util.UUID;

import com.trtr.life.FacingBlock;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 周转箱（docs/055 第 265 条）：带盖的木箱，拆下来里面的东西跟着走。右键打开；潜行空手右键封上、拆封；
 * 写了名字的工牌右键，就是那个工人的工具箱。
 */
public class ToteBlock extends FacingBlock implements EntityBlock {
    public static final BooleanProperty LABELLED = BooleanProperty.create("labelled");

    public ToteBlock(Properties properties) {
        super(properties, box(1, 0, 2, 15, 11, 14));
        registerDefaultState(defaultBlockState().setValue(LABELLED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LABELLED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(LABELLED, context.getItemInHand().has(StorageModule.TOTE_LABEL.get()));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ToteBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        UUID ref = stack.get(SettlerModule.SETTLER_REF.get());
        if (ref == null || !stack.is(SettlerModule.WORK_TAG.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof ToteBlockEntity tote)) return ItemInteractionResult.SUCCESS;
        Settlement settlement = server.getEntity(ref) instanceof SettlerEntity settler && !settler.isTrader() ? settler.settlement() : null;
        if (settlement == null || !settlement.canManage(player)) {
            say(player, Component.translatable("message.trtr.not_your_settler"));
            return ItemInteractionResult.CONSUME;
        }
        Component name = server.getEntity(ref).getName();
        tote.setLabel(new ToteLabel(Optional.of(ref), name, level.getDayTime() / 24000, pos));
        stack.remove(SettlerModule.SETTLER_REF.get());
        say(player, Component.translatable("message.trtr.tote.holder", name));
        level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8F, 1.0F);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof ToteBlockEntity tote)) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            boolean on = tote.label() == null;
            tote.setLabel(on ? new ToteLabel(Optional.empty(), tote.getName(), level.getDayTime() / 24000, pos) : null);
            say(player, Component.translatable(on ? "message.trtr.tote.sealed" : "message.trtr.tote.unsealed"));
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        } else if (tote.sealed()) {
            say(player, tote.label().text());
        } else {
            player.openMenu(tote);
            level.playSound(null, pos, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5F, 1.1F);
        }
        return InteractionResult.CONSUME;
    }

    private static void say(Player player, Component text) {
        player.displayClientMessage(text, true);
    }

    @Override
    public ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return level.getBlockEntity(pos) instanceof ToteBlockEntity tote ? tote.boxed() : super.getCloneItemStack(level, pos, state);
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
