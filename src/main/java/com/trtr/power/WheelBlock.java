package com.trtr.power;

import com.trtr.block.FacingShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 水轮与风车：水平轮轴，两端出力。上击水轮可以上下叠 1～4 格成一只大轮（{@link OvershotWheelBlock}），叠几格就是几格落差。
 * 下击水轮的桨叶和风车的帆画得比一格大，碰撞只算本格之内的部分。
 */
public class WheelBlock extends MechBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    /** 轮轴沿 Z 时的外形；沿 X 时转 90°。 */
    private static final VoxelShape WHEEL = Shapes.or(Block.box(5, 5, 0, 11, 11, 16), Block.box(0, 0, 2.5, 16, 16, 13.5));
    private static final VoxelShape SAILS = Shapes.or(Block.box(5, 5, 0, 11, 11, 16), Block.box(0, 0, 7, 16, 16, 9));

    private final SourceBlockEntity.Kind kind;
    private final VoxelShape alongZ;
    private final VoxelShape alongX;

    public WheelBlock(Properties properties, SourceBlockEntity.Kind kind) {
        super(properties, SourceBlockEntity::new);
        this.kind = kind;
        this.alongZ = kind == SourceBlockEntity.Kind.WINDMILL ? SAILS : WHEEL;
        this.alongX = FacingShapes.of(alongZ).get(Direction.EAST);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
    }

    public SourceBlockEntity.Kind kind() {
        return kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.Z ? alongZ : alongX;
    }

    /** 轮轴顺着玩家面对的方向：正对着轮面放。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    public boolean connects(BlockState state, Direction side) {
        return side.getAxis() == state.getValue(AXIS);
    }
}
