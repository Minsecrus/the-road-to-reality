package com.trtr.synthesis;

import com.trtr.block.RunningState;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.haulage.Carried;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Bayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 回转窑（docs/014 拜耳法最后一步；docs/018：驱动 1 kW）。机械负载，自带燃烧器：投木炭或焦炭当燃料，
 * 投氢氧化铝当料。转着才烧得起来，烧到 1300 K 起每秒 1 mol 氢氧化铝成氧化铝；空手取出氧化铝。
 */
public class RotaryKilnBlockEntity extends MechanicalBlockEntity implements com.trtr.fluid.ItemPort.Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double CAPACITY_MOL = 400;
    public static final double MAX_FUEL_KJ = 64 * Bayer.FUEL_PIECE_KJ;
    /** 每 mol 碳的热值：一块木炭 10 mol、3.9 MJ。 */
    public static final double KJ_PER_CARBON_MOL = 390;

    /** 漏斗往里添氢氧化铝，窑里的料存到这么多 mol 为止。 */
    public static final double CHARGE_PORT_MOL = 60;
    /** 氧化铝攒够这么多 mol，下面的漏斗才取走一份。 */
    public static final double PRODUCT_PORT_MOL = 10;

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
    private Mixture product = Mixture.empty(Heat.AMBIENT_K);
    private double fuelKJ;
    private double temperature = Heat.AMBIENT_K;

    public RotaryKilnBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.KILN_ENTITY.get(), pos, state);
    }

    public Mixture charge() {
        return charge;
    }

    public Mixture product() {
        return product;
    }

    public double temperatureK() {
        return temperature;
    }

    public double fuelKJ() {
        return fuelKJ;
    }

    public boolean addFuel(Mixture fuel) {
        double energy = fuel.amountOf(TRTRSubstances.CARBON) * KJ_PER_CARBON_MOL;
        if (energy <= 0 || fuelKJ + energy > MAX_FUEL_KJ + 1e-6) {
            return false;
        }
        fuelKJ += energy;
        setChanged();
        return true;
    }

    public boolean addCharge(Mixture added) {
        if (!added.contains(SynthesisSubstances.GIBBSITE) || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) {
            return false;
        }
        charge = charge.plusAll(added);
        setChanged();
        return true;
    }

    /** 窑筒一分钟才转一两圈，接慢轴。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return fuelKJ > 0 && charge.contains(SynthesisSubstances.GIBBSITE) ? Bayer.KILN_WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        boolean burning = ratio > 0 && fuelKJ > 0 && charge.contains(SynthesisSubstances.GIBBSITE);
        if (burning) {
            double carbon = Math.min(fuelKJ, Bayer.KILN_FUEL_KW * ratio) / KJ_PER_CARBON_MOL;
            fuelKJ = Math.max(0, fuelKJ - Bayer.KILN_FUEL_KW * ratio);
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                flue.second(server, worldPosition, com.trtr.process.Combustion.flueGas(Mixture.of(temperature, TRTRSubstances.CARBON, carbon),
                        carbon / com.trtr.process.Combustion.OXYGEN_IN_AIR * Bayer.KILN_EXCESS_AIR, 0.03));
            }
        }
        temperature = Bayer.kilnStep(temperature, ratio, burning, Atmosphere.ambientK(level, worldPosition));
        Bayer.Calcination result = Bayer.calcine(charge, temperature, ratio);
        charge = result.charge();
        temperature = result.temperatureK();
        // whatever came in with the hydroxide (a little red mud) goes out with the alumina
        if (!charge.contains(SynthesisSubstances.GIBBSITE) && !charge.isEmpty() && !result.product().isEmpty()) {
            product = product.plusAll(charge);
            charge = Mixture.empty(Heat.AMBIENT_K);
        }
        product = product.plusAll(result.product());
        shownBurning = burning;
        setChanged();
    }

    /** 漏斗口：氢氧化铝和燃料进。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        Mixture solids = solids(one);
        if (solids.contains(SynthesisSubstances.GIBBSITE)) {
            return charge.totalMoles() < CHARGE_PORT_MOL && charge.totalMoles() + solids.totalMoles() <= CAPACITY_MOL + 1e-9
                    && (simulate || addCharge(solids));
        }
        double energy = solids.amountOf(TRTRSubstances.CARBON) * KJ_PER_CARBON_MOL;
        return energy > 0 && fuelKJ + energy <= MAX_FUEL_KJ + 1e-6 && (simulate || addFuel(solids));
    }

    /** 漏斗口：攒够一份的氧化铝从下面接走。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (product.amountOf(SynthesisSubstances.ALUMINA) < PRODUCT_PORT_MOL) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = FluidItems.crystals(product);
        if (!simulate) {
            product = Mixture.empty(Heat.AMBIENT_K);
            setChanged();
        }
        return stack;
    }

    private static Mixture solids(ItemStack held) {
        return SynthesisBlockEntity.solidsOf(held);
    }

    @Override
    public boolean wants(ItemStack held) {
        Mixture solids = solids(held);
        return solids.contains(SynthesisSubstances.GIBBSITE) || solids.contains(TRTRSubstances.CARBON);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        Mixture solids = solids(held);
        if (solids.contains(SynthesisSubstances.GIBBSITE) ? addCharge(solids) : addFuel(solids)) {
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F);
        }
        useEmpty(player);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.getMainHandItem().isEmpty() && !product.isEmpty()) {
            ItemStack stack = FluidItems.crystals(product);
            product = Mixture.empty(Heat.AMBIENT_K);
            Carried.give(player, stack);
            setChanged();
        }
        player.displayClientMessage(Component.translatable("message.trtr.rotary_kiln", com.trtr.knowledge.Senses.heat(this, temperature),
                Math.round(fuelKJ / 1000), String.format(java.util.Locale.ROOT, "%.1f", charge.amountOf(SynthesisSubstances.GIBBSITE)),
                String.format(java.util.Locale.ROOT, "%.1f", product.amountOf(SynthesisSubstances.ALUMINA))), true);
    }

    @Override
    public void dropContents() {
        if (!charge.isEmpty()) {
            drop(FluidItems.crystals(charge));
        }
        if (!product.isEmpty()) {
            drop(FluidItems.crystals(product));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
        tag.put("product", MixtureNbt.write(product));
        tag.putDouble("fuel", fuelKJ);
        tag.putDouble("temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
        product = MixtureNbt.read(tag.getCompound("product"));
        fuelKJ = tag.getDouble("fuel");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }

    private boolean shownBurning;
    private final com.trtr.heat.Flue flue = new com.trtr.heat.Flue();

    /** 回转窑的 running 是“烧着”，不只是转着。 */
    @Override
    protected boolean showsRunning(double ratio) {
        return shownBurning;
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

    @Override
    public double keptEachSecond() {
        return 1 - Bayer.KILN_LOSS / Bayer.KILN_KJ_PER_K;
    }
}
