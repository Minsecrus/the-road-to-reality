package com.trtr.semiconductor;

import java.util.function.BiFunction;

import com.trtr.electric.RectifierBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 硅整流器：和汞弧整流器一样摆，只是不发光。 */
public class SiliconRectifierBlock extends RectifierBlock {
    public SiliconRectifierBlock(Properties properties, Enum<?> kind, VoxelShape shape, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, kind, shape, factory);
    }

    @Override
    public int getLightEmission(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return 0;
    }
}
