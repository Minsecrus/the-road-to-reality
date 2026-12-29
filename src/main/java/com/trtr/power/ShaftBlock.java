package com.trtr.power;

import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 沿一根轴线传动的部件：木轴、铁轴、凸轮轴、飞轮，以及派生的离合器和皮带轮。
 * 两端接传动；凸轮轴的侧面另外带往复式负载（见 TransmissionBlockEntity）。
 */
public class ShaftBlock extends MechBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

    private final double loss;
    private final boolean camshaft;
    private final VoxelShape[] shapes;

    /** @param radius 半径（1/16 格），决定外形 */
    public ShaftBlock(Properties properties, double loss, boolean camshaft, int radius,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, factory);
        this.loss = loss;
        this.camshaft = camshaft;
        int low = 8 - radius;
        int high = 8 + radius;
        this.shapes = new VoxelShape[] {Block.box(0, low, low, 16, high, high), Block.box(low, 0, low, high, 16, high),
                Block.box(low, low, 0, high, high, 16)};
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getClickedFace().getAxis());
    }

    @Override
    public boolean connects(BlockState state, Direction side) {
        return side.getAxis() == state.getValue(AXIS);
    }

    @Override
    public double loss() {
        return loss;
    }

    public boolean isCamshaft() {
        return camshaft;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(AXIS).ordinal()];
    }
}
