package com.trtr.power;

import com.trtr.process.Shafting;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 齿轮箱：六面都能接，用来转向、分流和变速。大齿轮装在 AXIS 那根轴上，四周四面是 12 齿的小齿轮，
 * 大齿轮换几倍的齿数，四周就转得快几倍、扭矩小几倍；反过来从四周往 AXIS 上传，就是减速。
 */
public class GearboxBlock extends MechBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;
    /** 大齿轮是小齿轮的几倍大；一倍就是只拐弯。 */
    public static final IntegerProperty RATIO = IntegerProperty.create("ratio", 1, Shafting.MAX_GEAR);

    public GearboxBlock(Properties properties) {
        super(properties, TransmissionBlockEntity::new);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y).setValue(RATIO, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS, RATIO);
    }

    /** 大齿轮套在点着的那根轴上。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis());
    }

    @Override
    public boolean connects(BlockState state, Direction side) {
        return true;
    }

    @Override
    public double loss() {
        return Shafting.GEARBOX_LOSS;
    }

    @Override
    public double drag() {
        return Shafting.GEARBOX_DRAG;
    }

    @Override
    public double inertia() {
        return Shafting.GEARBOX_INERTIA;
    }
}
