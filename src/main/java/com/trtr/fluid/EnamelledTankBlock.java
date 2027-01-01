package com.trtr.fluid;

import com.trtr.clay.ClayModule;
import com.trtr.clay.Glazing;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** 搪瓷罐：剥了瓷的地方露出黑铁和锈。 */
public class EnamelledTankBlock extends VesselBlock {
    public static final BooleanProperty CHIPPED = BooleanProperty.create("chipped");

    public EnamelledTankBlock(VesselKind kind, Properties properties) {
        super(kind, properties);
        registerDefaultState(defaultBlockState().setValue(CHIPPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CHIPPED);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        Glazing.Enamel enamel = entity.components().get(ClayModule.ENAMEL.get());
        return super.look(state, entity).setValue(CHIPPED, enamel != null && !enamel.sound());
    }
}
