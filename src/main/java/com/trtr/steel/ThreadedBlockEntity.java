package com.trtr.steel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 丝扣管、气管、电磁阀记着自己车的是什么螺纹：放下的物品上的组件，原版替它存。没车螺纹的（旧存档里的都是）什么也没记，和谁都接得上。
 */
public class ThreadedBlockEntity extends BlockEntity {
    public ThreadedBlockEntity(BlockPos pos, BlockState state) {
        super(SteelModule.THREADED_ENTITY.get(), pos, state);
    }

    /** 客户端也要知道，旁边放下一根管子时才画得对。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
