package com.trtr.steel;

import com.trtr.block.RunningState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 连铸机的铜模和夹辊段：自己不动，钢坯从里面穿过去的时候透着红光；漏了钢、冻住了，就糊着一坨凝钢。 */
public class StrandPartBlock extends Block {
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty CLOGGED = net.minecraft.world.level.block.state.properties.BooleanProperty.create("clogged");

    private final VoxelShape shape;

    public StrandPartBlock(Properties properties, VoxelShape shape) {
        super(properties.lightLevel(state -> RunningState.light(state, 12)));
        this.shape = shape;
        registerDefaultState(defaultBlockState().setValue(RunningState.RUNNING, false).setValue(CLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RunningState.RUNNING, CLOGGED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
