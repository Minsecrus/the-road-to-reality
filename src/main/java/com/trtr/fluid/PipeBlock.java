package com.trtr.fluid;

import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 管道（docs/018「容器与管道」）：流量 mB/秒、材质；木槽只能自流。六面都接，接着的面伸出一段。 */
public class PipeBlock extends ConnectedBlock {
    private final int flowMb;
    private final Material material;
    private final boolean gravityOnly;

    public PipeBlock(Properties properties, int flowMb, Material material, boolean gravityOnly) {
        super(properties, gravityOnly ? box(3, 4, 3, 13, 10, 13) : box(5, 5, 5, 11, 11, 11),
                gravityOnly ? PipeBlock::troughArm : side -> arm(side, 3));
        this.flowMb = flowMb;
        this.material = material;
        this.gravityOnly = gravityOnly;
    }

    private static VoxelShape troughArm(Direction side) {
        return switch (side) {
            case DOWN -> box(5, 0, 5, 11, 4, 11);
            case UP -> box(3, 4, 3, 13, 10, 13); // open on top: nothing sticks out
            case NORTH -> box(3, 4, 0, 13, 10, 3);
            case SOUTH -> box(3, 4, 13, 13, 10, 16);
            case WEST -> box(0, 4, 3, 3, 10, 13);
            case EAST -> box(13, 4, 3, 16, 10, 13);
        };
    }

    public int flowMb() {
        return flowMb;
    }

    public Material material() {
        return material;
    }

    public boolean gravityOnly() {
        return gravityOnly;
    }

    /** 液路上能接的邻居：管、槽、阀、容器；泵只在它的进出口两面。 */
    static boolean carriesLiquid(BlockState neighbour, Direction side) {
        Block block = neighbour.getBlock();
        return block instanceof PumpBlock ? neighbour.getValue(PumpBlock.FACING).getAxis() == side.getAxis()
                : block instanceof PipeBlock || block instanceof ValveBlock || block instanceof VesselBlock;
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return carriesLiquid(neighbour, side);
    }
}
