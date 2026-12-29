package com.trtr.chemworks;

import java.util.Map;
import java.util.function.Supplier;

import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.multiblock.FurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 硫磺炉：炉口敞着、顶上有烟嘴，外形不是整格。其余与通用炉窑方块相同。 */
public class SulfurBurnerBlock extends FurnaceCoreBlock {
    private final Map<Direction, VoxelShape> shapes = DeviceShapes.facings(DeviceShapes.SULFUR_BURNER);

    public SulfurBurnerBlock(Properties properties, Supplier<? extends BlockEntityType<? extends FurnaceBlockEntity>> type) {
        super(properties, type);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state.getValue(FACING));
    }
}
