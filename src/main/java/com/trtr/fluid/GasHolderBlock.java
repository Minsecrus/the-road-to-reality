package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 储气柜（docs/018「气体」）：常压储气，每格 40 mol。气管送来的气体存进来，装满后多余的继续往下游走。
 * 有红石信号时放气：每秒 2 mol 沿相连的气管送出。
 */
public class GasHolderBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
    public GasHolderBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(com.trtr.block.Looks.FILL);
    }

    /** 钟罩的高度：空、半、满（docs/033）。 */
    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof GasHolderBlockEntity holder ? state.setValue(com.trtr.block.Looks.FILL,
                com.trtr.block.Looks.fill(holder.contents().pressureAtm(), GasHolderBlockEntity.MAX_PRESSURE_ATM)) : state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GasHolderBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != FluidModule.GAS_HOLDER_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<GasHolderBlockEntity>) GasHolderBlockEntity::serverTick;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof GasHolderBlockEntity holder) {
            player.displayClientMessage(holder.status(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（docs/033，见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
