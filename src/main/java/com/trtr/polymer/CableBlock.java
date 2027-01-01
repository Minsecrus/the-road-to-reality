package com.trtr.polymer;

import com.trtr.electric.ConductorBlock;
import com.trtr.electric.ConductorBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** 绝缘电缆的方块：皮好着、起了细纹、裂到见铜，看得出来。 */
public class CableBlock extends ConductorBlock {
    public static final IntegerProperty CRACKS = IntegerProperty.create("cracks", 0, 2);

    public CableBlock(Properties properties) {
        super(properties, ConductorBlockEntity.Kind.WIRE, Block.box(5, 5, 5, 11, 11, 11), InsulatedCableBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(CRACKS, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CRACKS);
    }
}
