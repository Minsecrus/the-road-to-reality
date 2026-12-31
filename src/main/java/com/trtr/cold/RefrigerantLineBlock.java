package com.trtr.cold;

import com.trtr.fluid.ConnectedBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 制冷管：回路里走冷媒的那根细管，只接制冷管和回路上的四样部件（接在部件的进口或出口那一面）。
 * 它不是气管：里面的冷媒从不放到空气里，除非回路破了。
 */
public class RefrigerantLineBlock extends ConnectedBlock {
    public RefrigerantLineBlock(Properties properties) {
        super(properties, box(6, 6, 6, 10, 10, 10), side -> arm(side, 2.0));
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        if (neighbour.getBlock() instanceof RefrigerantLineBlock) {
            return true;
        }
        Direction facing = Circuit.facing(neighbour);
        if (facing == null) {
            return false;
        }
        boolean part = neighbour.is(ColdModule.AMMONIA_COMPRESSOR.get()) || neighbour.is(ColdModule.REFRIGERANT_CONDENSER.get())
                || neighbour.is(ColdModule.EXPANSION_VALVE.get()) || neighbour.is(ColdModule.EVAPORATOR_COIL.get());
        // Only the two ends of a part carry refrigerant: the inlet at its back, the outlet at its face.
        return part && side.getOpposite().getAxis() == facing.getAxis();
    }
}
