package com.trtr.power;

import com.trtr.process.Shafting;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 皮带轮（docs/018）：串在轴上的三级塔轮；用传动皮带右键，与 8 格内同向的另一只皮带轮挂上皮带，在平行轴之间传动。
 * 空手右键扳动拉杆，松开或张紧皮带；松着的时候潜行空手右键，把皮带拨到另一级。
 */
public class PulleyBlock extends ShaftBlock {
    public static final BooleanProperty ENGAGED = BooleanProperty.create("engaged");
    /** 皮带绕在塔轮的第几级：0 最大，2 最小。两头的塔轮大小相对，那一头总在对着的一级上。 */
    public static final IntegerProperty STEP = IntegerProperty.create("step", 0, Shafting.CONE_STEPS - 1);

    /** 塔轮掉了个头，只管外观：一条皮带两头的塔轮大小相对，皮带才是正的。 */
    public static final BooleanProperty FLIPPED = BooleanProperty.create("flipped");

    public PulleyBlock(Properties properties) {
        super(properties, Shafting.PULLEY_DRAG, Shafting.PULLEY_INERTIA, false, 7, 4, 13, PulleyBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(ENGAGED, true).setValue(STEP, Shafting.MIDDLE_STEP).setValue(FLIPPED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ENGAGED, STEP, FLIPPED);
    }

    @Override
    public double loss() {
        return Shafting.PULLEY_LOSS;
    }
}
