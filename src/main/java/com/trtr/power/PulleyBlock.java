package com.trtr.power;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 皮带轮（docs/018）：串在轴上；用传动皮带右键，与 8 格内同向的另一只皮带轮挂上皮带，在平行轴之间传动。
 * 空手右键扳动拉杆，松开或张紧皮带。
 */
public class PulleyBlock extends ShaftBlock {
    public static final BooleanProperty ENGAGED = BooleanProperty.create("engaged");

    public PulleyBlock(Properties properties) {
        super(properties, 0, false, 7, 4, 13, PulleyBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(ENGAGED, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ENGAGED);
    }
}
