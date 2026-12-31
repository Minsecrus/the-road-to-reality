package com.trtr.electric;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 同步灯的方块：放在断开的开关旁边，左右各挨着一条线。 */
public class SynchroscopeBlock extends Block implements EntityBlock {
    private static final VoxelShape SHAPE = Block.box(1, 0, 4, 15, 14, 12), TURNED = Block.box(4, 0, 1, 12, 14, 15);

    public SynchroscopeBlock(Properties properties) {
        super(properties.lightLevel(state -> state.getValue(LampBlock.LEVEL)));
        registerDefaultState(defaultBlockState().setValue(ElectricBlock.FACING, Direction.NORTH).setValue(LampBlock.LEVEL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ElectricBlock.FACING, LampBlock.LEVEL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(ElectricBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(ElectricBlock.FACING).getAxis() == Direction.Axis.Z ? SHAPE : TURNED;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SynchroscopeBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != ElectricModule.SYNCHROSCOPE_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<SynchroscopeBlockEntity>) SynchroscopeBlockEntity::tick;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SynchroscopeBlockEntity lamps) player.displayClientMessage(lamps.reading(), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
