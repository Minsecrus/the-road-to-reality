package com.trtr.chemworks;

import java.util.Map;

import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 水泥回转窑：FACING 是窑头（窑口）的方向。别的机器放下时出口背对玩家，窑头要给人看火、取熟料，所以朝着放它的人。
 * 六面仍都能接传动。
 */
public class CementKilnBlock extends MachineBlock {
    private final Map<Direction, VoxelShape> shapes = DeviceShapes.facings(DeviceShapes.CEMENT_KILN);

    public CementKilnBlock(Properties properties) {
        super(properties, DeviceShapes.CEMENT_KILN, CementKilnBlockEntity::new);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }
}
