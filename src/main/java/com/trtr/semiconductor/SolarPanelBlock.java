package com.trtr.semiconductor;

import java.util.function.BiFunction;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 太阳电池板：铺满了电池换一个样子。 */
public class SolarPanelBlock extends ElectricBlock {
    public SolarPanelBlock(Properties properties, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, Kind.PANEL, shape, factory);
        registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
    }

    /** {@link ElectricBlock} 要一个种类；电池板没有第二种。 */
    private enum Kind { PANEL }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FITTED);
    }
}
