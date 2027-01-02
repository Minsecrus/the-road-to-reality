package com.trtr.power;

import com.trtr.process.Shafting;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import org.jetbrains.annotations.Nullable;

/** 铁轴：一格一段，拿法兰接起来。法兰眼里是上死的螺栓，还是钉子、皮圈、橡胶圈，钉子断没断，都看得出来。 */
public final class FlangedShaftBlock extends ShaftBlock {
    public enum Flange implements StringRepresentable {
        BOLTED(null), PINNED(null), SHEARED(null), LEATHER(Shafting.Bush.LEATHER), RUBBER(Shafting.Bush.RUBBER);

        /** 螺栓外面套的软圈；没套是 null。 */
        @Nullable
        final Shafting.Bush bush;

        Flange(@Nullable Shafting.Bush bush) {
            this.bush = bush;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Flange> FLANGE = EnumProperty.create("flange", Flange.class);

    public FlangedShaftBlock(Properties properties) {
        super(properties, Shafting.IRON_SHAFT_DRAG, Shafting.IRON_SHAFT_INERTIA, false, 3, TransmissionBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(FLANGE, Flange.BOLTED));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FLANGE);
    }
}
