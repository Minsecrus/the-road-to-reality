package com.trtr.power;

import java.util.Locale;
import com.trtr.network.EnergyBuffer;
import com.trtr.network.PowerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** 飞轮（docs/018）：储能 20 kJ。供大于求时存，供不应求时放，吸收负载波动。 */
public class FlywheelBlockEntity extends MechanicalBlockEntity implements EnergyBuffer {
    private double stored;

    public FlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.FLYWHEEL_ENTITY.get(), pos, state);
    }

    @Override
    public EnergyBuffer buffer() {
        return this;
    }

    @Override
    public double storedJoules() {
        return stored;
    }

    @Override
    public double capacityJoules() {
        return PowerSettlement.FLYWHEEL_JOULES;
    }

    @Override
    public void setStoredJoules(double joules) {
        stored = Math.max(0, Math.min(capacityJoules(), joules));
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.flywheel_status",
                String.format(Locale.ROOT, "%.1f", stored / 1000), String.format(Locale.ROOT, "%.0f", capacityJoules() / 1000),
                status()), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("stored", stored);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stored = tag.getDouble("stored");
    }
}
