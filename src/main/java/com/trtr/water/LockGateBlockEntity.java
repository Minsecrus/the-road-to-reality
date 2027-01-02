package com.trtr.water;

import com.trtr.chem.Solution;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 一扇闸门最低的那一格记着：门关上时占掉的那几格水。开门时门洞里要有水，就是它；头一回开，从旁边的水里取。
 * 这样门开开关关，水不会多也不会少。
 */
public class LockGateBlockEntity extends BlockEntity {
    private double held;

    public LockGateBlockEntity(BlockPos pos, BlockState state) {
        super(WaterModule.LOCK_GATE_ENTITY.get(), pos, state);
    }

    void displace(ServerLevel level, boolean open, double milliBuckets, BlockPos beside) {
        if (open) {
            double short_ = milliBuckets - held;
            held = Math.max(0, held - milliBuckets);
            if (short_ > 0) Waters.draw(level, beside, short_, worldPosition);
        } else {
            held += milliBuckets;
        }
        setChanged();
    }

    void spill(ServerLevel level) {
        if (held <= 0) return;
        BlockPos into = worldPosition;
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos beside = worldPosition.relative(side);
            if (Standing.isWater(level, beside)) into = Waters.over(level, beside);
        }
        Waters.release(level, into, Solution.water(held), worldPosition);
        held = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("held", held);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        held = tag.getDouble("held");
    }
}
