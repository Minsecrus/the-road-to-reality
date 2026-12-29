package com.trtr.rockbreak;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 木支柱（docs/019 二）：撑住正上方的顶板和它的四邻。可以一根接一根立高。 */
public class TimberPropBlock extends Block {
    /** 圆木柱，底下垫板，顶上柱帽。 */
    private static final VoxelShape SHAPE = Shapes.or(Block.box(5, 1, 5, 11, 14, 11), Block.box(3, 0, 5, 13, 1, 11),
            Block.box(2, 14, 4.5, 14, 16, 11.5));

    public TimberPropBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
