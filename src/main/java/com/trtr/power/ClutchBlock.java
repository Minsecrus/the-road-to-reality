package com.trtr.power;

import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 离合器（docs/018 自动化 执行器）：串在轴上，接到红石信号时断开，信号消失时接通。 */
public class ClutchBlock extends ShaftBlock {
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public ClutchBlock(Properties properties) {
        super(properties, Shafting.WOODEN_SHAFT_DRAG, Shafting.WOODEN_SHAFT_INERTIA, false, 5, 1, 15, TransmissionBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context)
                .setValue(POWERED, context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    @Override
    public boolean connects(BlockState state, Direction side) {
        return !state.getValue(POWERED) && super.connects(state, side);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbor, BlockPos from, boolean moved) {
        if (level.isClientSide()) return;
        boolean powered = level.hasNeighborSignal(pos);
        if (powered != state.getValue(POWERED)) {
            level.setBlock(pos, state.setValue(POWERED, powered), 3);
            if (level.getBlockEntity(pos) instanceof MechanicalBlockEntity entity) {
                entity.rejoinNetwork();
            }
        }
    }
}
