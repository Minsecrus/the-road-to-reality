package com.trtr.chemworks;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.SodaRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 碳化塔（docs/014 M4b 索尔维循环）：氨盐水吸收气路送来的 CO2，低于 310 K 析出碳酸氢钠，
 * 母液（氯化铵）舀去蒸氨塔。液温高了什么也不析出——塔要晾凉。
 */
public class CarbonatingTowerBlockEntity extends BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.GasReceiver {
    public static final double CAPACITY_MB = 2000;
    public static final double CO2_CAP_MOL = 80;

    private Solution liquor = Solution.EMPTY;
    private Mixture sediment = Mixture.empty(Heat.AMBIENT_K);
    private double co2;

    public CarbonatingTowerBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.CARBONATING_TOWER_ENTITY.get(), pos, state);
    }

    public Solution liquor() {
        return liquor;
    }

    public Mixture sediment() {
        return sediment;
    }

    public double co2() {
        return co2;
    }

    public void setLiquor(Solution liquor) {
        this.liquor = liquor;
        setChanged();
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double taken = Math.min(gas.amountOf(TRTRSubstances.CARBON_DIOXIDE), Math.max(0, CO2_CAP_MOL - co2));
        if (taken <= 0) {
            return gas;
        }
        co2 += taken;
        setChanged();
        return gas.plus(TRTRSubstances.CARBON_DIOXIDE, -taken);
    }

    @Override
    public void stepSecond() {
        if (!liquor.isEmpty()) {
            liquor = liquor.atTemperature(Heat.step(liquor.temperatureK(), Heat.AMBIENT_K));
        }
        if (co2 > 1e-9 && !liquor.isEmpty()) {
            SodaRules.Carbonation step = SodaRules.carbonate(liquor, co2);
            if (step.co2UsedMol() > 0) {
                liquor = step.liquor();
                co2 -= step.co2UsedMol();
                sediment = sediment.plusAll(step.crystals());
            }
        }
        setChanged();
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return ChemFluids.isFluidItem(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        boolean moved = ChemFluids.useFluidItem(stack, player, CAPACITY_MB, () -> liquor, next -> liquor = next);
        if (moved) {
            setChanged();
        }
        return moved;
    }

    /** 空手刮出析出的碳酸氢钠。 */
    @Override
    public void useEmpty(Player player) {
        if (sediment.isEmpty()) {
            return;
        }
        KnappingMenu.give(player, FluidItems.crystals(sediment));
        sediment = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.carbonating_tower.status",
                Math.round(liquor.volumeMb()), Math.round(CAPACITY_MB), Math.round(liquor.temperatureK()),
                String.format(java.util.Locale.ROOT, "%.1f", co2),
                String.format(java.util.Locale.ROOT, "%.1f", sediment.totalMoles()));
    }

    @Override
    public void dropContents() {
        if (level != null && !sediment.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition, FluidItems.crystals(sediment));
            sediment = Mixture.empty(Heat.AMBIENT_K);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", liquor.waterMb());
        tag.putDouble("temperature", liquor.temperatureK());
        tag.put("solutes", MixtureNbt.write(liquor.solutes()));
        tag.put("sediment", MixtureNbt.write(sediment));
        tag.putDouble("co2", co2);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        liquor = Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
        sediment = MixtureNbt.read(tag.getCompound("sediment"));
        co2 = tag.getDouble("co2");
    }
}
