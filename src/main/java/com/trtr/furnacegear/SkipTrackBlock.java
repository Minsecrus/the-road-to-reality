package com.trtr.furnacegear;

import com.trtr.block.FacingShapes;
import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 料车轨：一格格叠在上料机上面，直到和料钟一样高。CAR 是料车此刻正停在这一格。 */
public class SkipTrackBlock extends Block {
    public static final DirectionProperty FACING = MachineBlock.FACING;
    public static final BooleanProperty CAR = BooleanProperty.create("car");
    private static final FacingShapes SHAPES = FacingShapes.of(Block.box(1, 0, 0, 15, 16, 6));

    public SkipTrackBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, net.minecraft.core.Direction.NORTH).setValue(CAR, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CAR);
    }

    /** 叠在上料机或另一段轨上时跟着它的方向，否则朝玩家面对的方向。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState below = context.getLevel().getBlockState(context.getClickedPos().below());
        return defaultBlockState().setValue(FACING, below.getBlock() instanceof SkipTrackBlock || below.is(FurnaceGearModule.SKIP_HOIST.get())
                ? below.getValue(FACING) : context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
}
