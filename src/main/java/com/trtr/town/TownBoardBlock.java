package com.trtr.town;

import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** 告示牌（{@link TownBoardBlockEntity}）：空手看全部，连同哪几处停了电、断了谁会怎样。比较器读最急的那一行。 */
public class TownBoardBlock extends FacingBlock implements EntityBlock {
    public TownBoardBlock(Properties properties) {
        super(properties, Shapes.or(box(0, 0, 7, 2, 16, 9), box(14, 0, 7, 16, 16, 9), box(0, 12, 6.5, 16, 16, 7.5)));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TownBoardBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, now, entity) -> {
            if (entity instanceof TownBoardBlockEntity board) TownBoardBlockEntity.tick(world, pos, now, board);
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof TownBoardBlockEntity board) board.tell(player);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TownBoardBlockEntity board ? board.signal() : 0;
    }
}
