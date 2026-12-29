package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 旗（docs/021 五）：一根杆子一块布。仓库旗把周围的容器划作公共仓库；
 * 采集旗、田旗、林旗、柴堆场旗是工位，朝向是放下时玩家面对的方向（柴堆场旗用它决定柴堆的位置）。
 */
public class FlagBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(6, 0, 6, 10, 16, 10);
    /** 放下仓库旗时，在这个距离内找聚落挂上。 */
    static final int ATTACH_RANGE = 48;

    public FlagBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (level instanceof ServerLevel server && state.is(SettlerModule.STORAGE_FLAG.get()) && !oldState.is(this)) {
            Settlement settlement = SettlementData.get(server).at(pos);
            if (settlement != null) settlement.addStorage(pos);
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (level instanceof ServerLevel server && state.is(SettlerModule.STORAGE_FLAG.get()) && !newState.is(this)) {
            for (Settlement settlement : SettlementData.get(server).all()) {
                settlement.removeStorage(pos);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
