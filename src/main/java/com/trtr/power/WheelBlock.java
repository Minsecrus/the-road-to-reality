package com.trtr.power;

import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * 水轮与风车：水平轮轴，两端出力。上击水轮可以上下叠 1～4 格成一只大轮，叠几格就是几格落差。
 */
public class WheelBlock extends MechBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    private final SourceBlockEntity.Kind kind;

    public WheelBlock(Properties properties, SourceBlockEntity.Kind kind) {
        super(properties, SourceBlockEntity::new);
        this.kind = kind;
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.X));
    }

    public SourceBlockEntity.Kind kind() {
        return kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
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
