package com.trtr.radiation;

import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** 固定式辐射监测仪的方块。STATUS：0 没电，1 正常，2 超限报警。 */
public class MonitorBlock extends ElectricBlock {
    public static final IntegerProperty STATUS = IntegerProperty.create("status", 0, 2);

    public MonitorBlock(Properties properties) {
        super(properties, MonitorBlockEntity.Kind.MONITOR, Block.box(2, 0, 4, 14, 14, 12), MonitorBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(STATUS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(STATUS);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    /** 四面和下面都给信号；正常才有，没电、报警都断：断了就是该停。 */
    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(STATUS) == 1 ? 15 : 0;
    }
}
