package com.trtr.bloomery;

import com.trtr.forge.BlastTarget;
import com.trtr.power.BlastReceiver;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 风口（docs/013 竖炉）：把风箱的风交给炉子。皮风箱认 {@link BlastTarget}，水力风箱认 {@link BlastReceiver}，
 * 两个接口的 pump() 是同一个意思。每个风口各记各的风量，同时送风的风口数决定风口温度。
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
        pump();
        return true;
    }

    @Override
    public void pump() {
        BloomeryBlockEntity furnace = furnace();
        if (furnace != null) {
            furnace.blast(worldPosition);
        }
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
