package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.GasReceiver;
import com.trtr.heat.Fires;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 管式炉（docs/014 合金钢：WO3 氢还原得钨粉）。料舟里放三氧化钨或黑钨矿，下面生火到 1100 K，
 * 通氢气：每秒至多 6 mol 氢气参加还原，水汽和没用完的气体从出口那一面出去。空手取出料舟里的粉。
 */
public class TubeFurnaceBlockEntity extends SynthesisBlockEntity implements GasReceiver, com.trtr.fluid.ItemPort.Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double HYDROGEN_MOL_PER_SECOND = 6;
    public static final double CAPACITY_MOL = 100;

    /** 扩展点：料舟里通别的气也能做的反应（latechem 的 Brin 法通氧成过氧化钡）。 */
    private static final java.util.List<com.trtr.chem.Reaction> GAS_REACTIONS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerGasReaction(com.trtr.chem.Reaction reaction) {
        GAS_REACTIONS.add(reaction);
    }

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
    private Mixture buffer = Mixture.empty(Heat.AMBIENT_K);
    private double temperature = Heat.AMBIENT_K;

    public TubeFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.TUBE_FURNACE_ENTITY.get(), pos, state);
    }

    public Mixture charge() {
        return charge;
    }

    public double temperatureK() {
        return temperature;
    }

    public boolean add(Mixture added) {
        if (added.isEmpty() || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) {
            return false;
        }
        charge = charge.plusAll(added);
        setChanged();
        return true;
    }

    /** 漏斗口（docs/014）：往料舟投料。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Mixture added = solidsOf(one);
        if (added.isEmpty() || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) return false;
        if (!simulate) add(added);
        return true;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        if (GasRouting.busy(this)) {
            return gas;
        }
        Mixture[] result = accept(buffer, gas, BUFFER_MOL);
        buffer = result[0];
        setChanged();
        return result[1];
    }

    @Override
    public void stepSecond() {
        double fire = Fires.underK(level, worldPosition);
        temperature = Fires.warm(level, worldPosition, temperature, charge);
        if (!Double.isNaN(fire) && fire - temperature < 5 && fire > temperature) {
            temperature = fire; // the tube sits in the fire: within a few kelvin it is at the fire's temperature
        }
        Mixture[] parts = split(buffer, HYDROGEN_MOL_PER_SECOND);
        buffer = parts[1];
        Mixture gas = parts[0];
        double hydrogen = gas.amountOf(TRTRSubstances.HYDROGEN);
        if (hydrogen > 1e-9 && !charge.isEmpty()) {
            Mixture settled = SynthesisReactions.HYDROGEN_REDUCTION.settle(
                    charge.plus(TRTRSubstances.HYDROGEN, hydrogen).atTemperature(temperature));
            double left = settled.amountOf(TRTRSubstances.HYDROGEN);
            charge = settled.filter(substance -> !substance.equals(TRTRSubstances.HYDROGEN) && !substance.equals(TRTRSubstances.WATER))
                    .atTemperature(Heat.AMBIENT_K);
            gas = gas.plus(TRTRSubstances.HYDROGEN, left - hydrogen);
        }
        // 扩展反应（Brin 法通氧）：登记过的反应在料舟温度下与送进来的气体求解。
        if (!GAS_REACTIONS.isEmpty() && !charge.isEmpty() && !gas.isEmpty()) {
            com.trtr.chem.ReactionRegistry registry = new com.trtr.chem.ReactionRegistry();
            GAS_REACTIONS.forEach(registry::register);
            Mixture before = gas;
            Mixture settled = registry.settle(charge.plusAll(before).atTemperature(temperature));
            charge = settled.filter(s -> s.phaseAt(temperature) != com.trtr.chem.Substance.Phase.GAS).atTemperature(Heat.AMBIENT_K);
            gas = settled.filter(s -> s.phaseAt(temperature) == com.trtr.chem.Substance.Phase.GAS).atTemperature(Heat.AMBIENT_K);
        }
        send(gas);
    }

    @Override
    public boolean wants(ItemStack held) {
        return !solidsOf(held).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (add(solidsOf(held))) {
            held.consume(1, player);
            sound(SoundEvents.SAND_PLACE, 1.0F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!charge.isEmpty()) {
            give(player, FluidItems.crystals(charge));
            charge = Mixture.empty(Heat.AMBIENT_K);
            sound(SoundEvents.ITEM_PICKUP, 1.0F);
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        if (!charge.isEmpty()) {
            drop(FluidItems.crystals(charge));
        }
    }

    @Override
    public Component status() {
        return top(Component.translatable("message.trtr.tube_furnace", com.trtr.knowledge.Senses.heat(this, temperature)), charge);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
        tag.put("buffer", MixtureNbt.write(buffer));
        tag.putDouble("temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
        buffer = MixtureNbt.read(tag.getCompound("buffer"));
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return temperature;
    }

    @Override
    public void holdK(double kelvin) {
        temperature = kelvin;
    }
}
