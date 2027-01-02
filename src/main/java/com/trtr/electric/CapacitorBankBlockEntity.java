package com.trtr.electric;

import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电容器组：铝箔夹油纸，泡在油里。它占的无功和电动机正好相反，放在电动机旁边，磁场要的电流就在它们俩之间来回，
 * 不用从发电机一路送来。补过了头，电流又大起来。
 */
public class CapacitorBankBlockEntity extends ElectricBlockEntity implements Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    /** 投入几组，kvar。 */
    public static final int[] STEPS = {1, 2, 4, 8, 16, 0};
    private int step;

    public CapacitorBankBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.CAPACITOR_ENTITY.get(), pos, state);
    }

    public enum Kind { CAPACITOR, TRANSFORMER, RECTIFIER }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return supply.alternating() && super.accepts(supply);
    }

    /** 此刻投入的，kvar。 */
    public int kvar() {
        return STEPS[step];
    }

    /** 哪一档最合适，kvar：补上以后剩下的无功最少。线上没有交流电就保持原样。 */
    public int bestKvar() {
        if (!accepts(lastResult().supply()) || !energised()) return kvar();
        double load = lastResult().reactive() / 1000 + kvar();
        int best = kvar();
        for (int each : STEPS) if (Math.abs(load - each) < Math.abs(load - best)) best = each;
        return best;
    }

    @Override
    public double reactiveVars() {
        return -1000.0 * STEPS[step];
    }

    public void nextStep() {
        step = (step + 1) % STEPS.length;
        setChanged();
    }

    /** 空手右键看功率因数，蹲下换一档。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) nextStep();
        player.displayClientMessage(Component.translatable("message.trtr.capacitor", STEPS[step],
                String.format(java.util.Locale.ROOT, "%.2f", lastResult().powerFactor())), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("step", step);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        step = Math.floorMod(tag.getInt("step"), STEPS.length);
    }
}
