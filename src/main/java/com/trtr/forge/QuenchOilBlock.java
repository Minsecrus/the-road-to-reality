package com.trtr.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 淬火油罐（docs/013 淬火介质·油）：一罐动物脂。夹着热件的火钳对它右键即油淬，见 TongsItem。 */
public class QuenchOilBlock extends Block {
    /** 敞口的罐：油面在 9 像素高。 */
    private static final VoxelShape SHAPE =
            Shapes.join(Block.box(2, 0, 2, 14, 12, 14), Block.box(4, 9, 4, 12, 12, 12), BooleanOp.ONLY_FIRST);

    public QuenchOilBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
