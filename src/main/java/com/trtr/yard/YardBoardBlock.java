package com.trtr.yard;

import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;

/** 货场牌（{@link YardBoardBlockEntity}）：空手看，潜行空手换“装车”“卸车”，拿着一样货右键是只管这样货。 */
public class YardBoardBlock extends FacingBlock implements EntityBlock {
    public static final BooleanProperty LOADING = BooleanProperty.create("loading");

    public YardBoardBlock(Properties properties) {
        super(properties, Shapes.or(box(1, 0, 7, 3, 16, 9), box(13, 0, 7, 15, 16, 9), box(0, 4, 6.5, 16, 16, 7.5)));
        registerDefaultState(defaultBlockState().setValue(LOADING, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LOADING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new YardBoardBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, now, entity) -> {
            if (entity instanceof YardBoardBlockEntity board) YardBoardBlockEntity.tick(world, pos, now, board);
        };
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Component name = stack.get(DataComponents.CUSTOM_NAME);
        if (name != null && level.getBlockEntity(pos) instanceof YardBoardBlockEntity board) board.rename(name);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || stack.is(com.trtr.settler.SettlerModule.WORK_TAG.get()) || !(level.getBlockEntity(pos) instanceof YardBoardBlockEntity board)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            board.only(stack);
            board.tell(player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof YardBoardBlockEntity board)) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            level.setBlockAndUpdate(pos, state.cycle(LOADING));
            level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.7F, 1.2F);
        }
        board.tell(player);
        return InteractionResult.CONSUME;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof YardBoardBlockEntity board ? board.signal() : 0;
    }
}
