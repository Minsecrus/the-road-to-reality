package com.trtr.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 烧成的炭堆：挖开掉落 COUNT 块木炭。高度随块数，一眼看出封得好不好。 */
public class CharcoalHeapBlock extends Block {
    public static final IntegerProperty COUNT = IntegerProperty.create("count", 1, 3);
    private static final VoxelShape[] SHAPES = {slumped(6), slumped(11), slumped(16)};

    /** 顶上三层往中间收。 */
    private static VoxelShape slumped(int height) {
        return Shapes.or(Block.box(0, 0, 0, 16, height - 3, 16), Block.box(1, height - 3, 1, 15, height - 2, 15),
                Block.box(2, height - 2, 2, 14, height - 1, 14), Block.box(4, height - 1, 4, 12, height, 12));
    }

    public CharcoalHeapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(COUNT, 3));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(COUNT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(COUNT) - 1];
    }
}
