package com.trtr.fluid;

import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 管道（docs/018「容器与管道」）：流量 mB/秒、材质；木槽只能自流。六面都接。 */
public class PipeBlock extends Block {
    static final VoxelShape SHAPE = Block.box(4, 4, 4, 12, 12, 12);

    private final int flowMb;
    private final Material material;
    private final boolean gravityOnly;

    public PipeBlock(Properties properties, int flowMb, Material material, boolean gravityOnly) {
        super(properties);
        this.flowMb = flowMb;
        this.material = material;
        this.gravityOnly = gravityOnly;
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

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
