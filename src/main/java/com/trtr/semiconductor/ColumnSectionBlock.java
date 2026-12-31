package com.trtr.semiconductor;

import com.trtr.block.OpenModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 精馏柱的一节：玻璃管里填着碎玻璃圈。只管自己叠了多高，规则在 {@link RectifyingColumnBlockEntity}。 */
public class ColumnSectionBlock extends Block {
    private final VoxelShape shape;

    public ColumnSectionBlock(Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return OpenModel.SHADE;
    }
}
