package com.trtr.ironworks;

import com.trtr.block.FacingShapes;
import com.trtr.power.MachineBlock;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 轮廓随朝向转的机器。FACING 对蒸汽机、轧机、机床是操作的一面，放置时朝玩家；
 * 鼓风机的 FACING 是出风口，照 {@link MachineBlock} 的规矩朝玩家面对的方向。
 */
public class FacingMachineBlock extends MachineBlock {
    private final FacingShapes shapes;
    private final boolean facesPlacer;

    public FacingMachineBlock(Properties properties, VoxelShape north, boolean facesPlacer,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, north, factory);
        this.shapes = FacingShapes.of(north);
        this.facesPlacer = facesPlacer;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return facesPlacer ? defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite())
                : super.getStateForPlacement(context);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }
}
