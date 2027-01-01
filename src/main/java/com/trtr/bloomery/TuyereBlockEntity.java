package com.trtr.bloomery;

import com.trtr.forge.BlastTarget;
import com.trtr.power.BlastReceiver;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 风口（docs/013 竖炉）：把风箱的风交给炉子。风箱认 {@link BlastTarget}，活塞鼓风机认 {@link BlastReceiver}，
 * 两边是同一个意思。每个风口各记各的风量，同时送风的风口数决定风口温度。
 */
public class TuyereBlockEntity extends BlockEntity implements BlastTarget, BlastReceiver {
    public TuyereBlockEntity(BlockPos pos, BlockState state) {
        super(BloomeryModule.TUYERE_ENTITY.get(), pos, state);
    }

    public BloomeryBlockEntity furnace() {
        return level == null ? null : BloomeryBlockEntity.find(level, worldPosition);
    }

    @Override
    public boolean blast() {
        BloomeryBlockEntity furnace = furnace();
        return furnace != null && furnace.blast(worldPosition);
    }

    @Override
    public void pump() {
        blast();
    }

    @Override
    public BlockPos blownInto(BlockPos at) {
        BloomeryBlockEntity furnace = furnace();
        return furnace == null ? at : furnace.getBlockPos();
    }

    @Override
    public boolean isLit() {
        BloomeryBlockEntity furnace = furnace();
        return furnace != null && furnace.isLit();
    }

    @Override
    public Component status() {
        BloomeryBlockEntity furnace = furnace();
        return furnace == null ? Component.translatable("message.trtr.bloomery.no_furnace") : furnace.status();
    }
}
