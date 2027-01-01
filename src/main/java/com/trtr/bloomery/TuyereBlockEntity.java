package com.trtr.bloomery;

import com.trtr.forge.BlastTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 风口（docs/013 竖炉）：把风箱的风交给炉子。每个风口各记各的风，几只风口的风加在一起烧炉缸里的炭。
 */
public class TuyereBlockEntity extends BlockEntity implements BlastTarget {
    public TuyereBlockEntity(BlockPos pos, BlockState state) {
        super(BloomeryModule.TUYERE_ENTITY.get(), pos, state);
    }

    public BloomeryBlockEntity furnace() {
        return level == null ? null : BloomeryBlockEntity.find(level, worldPosition);
    }

    @Override
    public boolean blow(double mol, double kelvin) {
        BloomeryBlockEntity furnace = furnace();
        return furnace != null && furnace.blow(worldPosition, mol, kelvin);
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
