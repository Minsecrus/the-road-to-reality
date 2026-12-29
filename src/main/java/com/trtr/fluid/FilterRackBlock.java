package com.trtr.fluid;

import com.trtr.block.Looks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** 滤布架：多一个“铺了滤布”的外观属性（docs/033）；滤布用尽或取走后架子是空的。 */
public class FilterRackBlock extends VesselBlock {
    public FilterRackBlock(Properties properties) {
        super(VesselKind.FILTER_RACK, properties);
        registerDefaultState(defaultBlockState().setValue(Looks.FITTED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FITTED);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        BlockState shown = super.look(state, entity);
        return entity instanceof VesselBlockEntity vessel ? shown.setValue(Looks.FITTED, vessel.cloth() > 0) : shown;
    }
}
