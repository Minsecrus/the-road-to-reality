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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 沿一根轴线传动的部件：木轴、铁轴、凸轮轴、飞轮，以及派生的离合器和皮带轮。
 * 两端接传动；凸轮轴的侧面另外带往复式负载（见 TransmissionBlockEntity）。
 */
public class ShaftBlock extends MechBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.AXIS;

    private static final int SHAFT_RADIUS = 3;

    private final double drag;
    private final double inertia;
    private final boolean camshaft;
    private final VoxelShape[] shapes;

    /**
     * @param drag    轴承的摩擦扭矩，N·m
     * @param inertia 转动惯量，kg·m²
     * @param radius  半径（1/16 格），决定外形
     */
    public ShaftBlock(Properties properties, double drag, double inertia, boolean camshaft, int radius,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        this(properties, drag, inertia, camshaft, radius, 0, 16, factory);
    }

    /** 轴上套着轮子：轮子半径 radius，从 low 到 high（沿轴线，1/16 格），其余部分是 {@link #SHAFT_RADIUS} 粗的轴。 */
    public ShaftBlock(Properties properties, double drag, double inertia, boolean camshaft, int radius, int low, int high,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, factory);
        this.drag = drag;
        this.inertia = inertia;
        this.camshaft = camshaft;
        this.shapes = new VoxelShape[3];
        for (Direction.Axis axis : Direction.Axis.values()) {
            shapes[axis.ordinal()] = Shapes.or(rod(axis, Math.min(radius, SHAFT_RADIUS), 0, 16), rod(axis, radius, low, high));
        }
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Y));
    }

    private static VoxelShape rod(Direction.Axis axis, int radius, int low, int high) {
        int near = 8 - radius;
        int far = 8 + radius;
        return switch (axis) {
            case X -> Block.box(low, near, near, high, far, far);
            case Y -> Block.box(near, low, near, far, high, far);
            case Z -> Block.box(near, near, low, far, far, high);
        };
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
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
    public double drag() {
        return drag;
    }

    @Override
    public double inertia() {
        return inertia;
    }

    public boolean isCamshaft() {
        return camshaft;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes[state.getValue(AXIS).ordinal()];
    }
}
