package com.trtr.steel;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 丝扣管记着自己车的是什么螺纹：放下的物品上的组件，原版替它存。 */
public class ScrewedPipeBlockEntity extends BlockEntity {
    public ScrewedPipeBlockEntity(BlockPos pos, BlockState state) {
        super(SteelModule.SCREWED_PIPE_ENTITY.get(), pos, state);
    }
}
