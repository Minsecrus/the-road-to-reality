package com.trtr.electric;

import java.util.function.BiFunction;

import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 变压器线圈、整流器：铁芯在背着玩家的那一面。旁边有一只铁芯正对着这里的，就转过去和它对上。绕了多少线看得见（{@link Looks#FILL}）。 */
public class CoilBlock extends ElectricBlock implements Looks.Source {
    public CoilBlock(Properties properties, Enum<?> kind, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, kind, shape, factory);
        registerDefaultState(defaultBlockState().setValue(Looks.FILL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(Looks.FILL);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof TransformerCoilBlockEntity coil ? state.setValue(Looks.FILL, coil.windingLook()) : state;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState next = context.getLevel().getBlockState(context.getClickedPos().relative(side));
            if (next.getBlock() instanceof CoilBlock && next.getValue(FACING) == side) {
                return defaultBlockState().setValue(FACING, side.getOpposite());
            }
        }
        return super.getStateForPlacement(context);
    }
}
