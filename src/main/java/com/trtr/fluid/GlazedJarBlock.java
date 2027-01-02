package com.trtr.fluid;

import com.trtr.clay.Glazing;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** 釉陶罐：釉和坯不合的，面上看得出开片、剥釉。 */
public class GlazedJarBlock extends VesselBlock {
    /** 次序同 {@link com.trtr.process.Fusing.Fit}。 */
    public enum Glaze implements StringRepresentable {
        SOUND, CRAZED, FLAKED;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Glaze> GLAZE = EnumProperty.create("glaze", Glaze.class);

    public GlazedJarBlock(VesselKind kind, Properties properties) {
        super(kind, properties);
        registerDefaultState(defaultBlockState().setValue(GLAZE, Glaze.SOUND));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(GLAZE);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return super.look(state, entity).setValue(GLAZE, Glaze.values()[Glazing.jar(entity.components()).ordinal()]);
    }
}
