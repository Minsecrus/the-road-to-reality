package com.trtr.pharma;

import com.trtr.synthesis.RunningSynthesisBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 发酵罐：圆筒罐身、顶上的空气滤筒和搅拌头、腰上的冷却夹套。
 * 罐是封死的，里面装了多少从外面看不出来——空手右键看一行状态；搅拌起来倒是看得出来（running）。
 */
public class FermenterBlock extends RunningSynthesisBlock {
    /** 底座、罐身、顶盖和滤筒。 */
    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(3, 0, 3, 13, 1, 13), Block.box(2, 1, 2, 14, 13, 14),
            Block.box(4, 13, 4, 12, 15, 12), Block.box(6.5, 15, 6.5, 9.5, 16, 9.5));

    public FermenterBlock(Properties properties) {
        super(properties, FermenterBlockEntity::new, 0);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
