package com.trtr.upkeep;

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

/** 检修牌（{@link RepairBoardBlockEntity}）：挂在墙上的黑板，维修工的工位。空手看全部毛病和备件；比较器读最急的那一处。 */
public class RepairBoardBlock extends FacingBlock implements EntityBlock {
    public RepairBoardBlock(Properties properties) {
        super(properties, box(0, 1, 14, 16, 15, 16));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RepairBoardBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, now, entity) -> {
            if (entity instanceof RepairBoardBlockEntity board) RepairBoardBlockEntity.tick(world, pos, now, board);
        };
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof RepairBoardBlockEntity board) board.tell(player);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RepairBoardBlockEntity board ? board.signal() : 0;
    }
}
