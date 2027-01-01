package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.GasReceiver;
import com.trtr.heat.Fires;
import com.trtr.process.Sintering;
import com.trtr.process.SynGas;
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
 * 变换炉（docs/014）：CO + H2O → CO2 + H2，Fe3O4 催化，600～750 K。下面垫篝火正好落在窗口里，
 * 垫炉子则太热。炉里要有水：水汽化吸的热与变换放的热大致相抵。
 */
public class ShiftConverterBlockEntity extends SynthesisBlockEntity
        implements GasReceiver, CatalystBlock.Holder, com.trtr.fluid.LiquidPort, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double MAX_WATER_MB = 4000;
    /** 每秒过炉的气体 mol。 */
    public static final double THROUGHPUT_MOL = 20;

    private Mixture buffer = Mixture.empty(Heat.AMBIENT_K);
    private double waterMb;
    private double temperature = Heat.AMBIENT_K;
    private ItemStack catalyst = ItemStack.EMPTY;

    public ShiftConverterBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.SHIFT_ENTITY.get(), pos, state);
    }

    public double temperatureK() {
        return temperature;
    }

    public void setTemperatureK(double temperatureK) {
        temperature = temperatureK;
    }

    public double waterMb() {
        return waterMb;
    }

    public double activity() {
        return catalyst.isEmpty() ? 0 : SynthesisModule.activity(catalyst);
    }

    public ItemStack catalyst() {
        return catalyst;
    }

    public boolean install(ItemStack stack) {
        if (!catalyst.isEmpty() || !stack.is(SynthesisModule.SHIFT_CATALYST.get())) {
            return false;
        }
        catalyst = stack.copyWithCount(1);
        setChanged();
        return true;
    }

    public double addWater(double milliBuckets) {
        double accepted = Math.max(0, Math.min(milliBuckets, MAX_WATER_MB - waterMb));
        waterMb += accepted;
        setChanged();
        return accepted;
    }

    // —— 液口（docs/027 LiquidPort）：只进清水 ——

    @Override
    public double freeMb() {
        return Math.max(0, MAX_WATER_MB - waterMb);
    }

    @Override
    public double fill(Solution incoming) {
        if (!incoming.solutes().isEmpty() || !incoming.suspended().isEmpty()) {
            return 0;
        }
        return addWater(incoming.waterMb());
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
        Mixture[] parts = split(buffer, THROUGHPUT_MOL);
        buffer = parts[1];
        SynGas.Shift shift = SynGas.shift(parts[0], waterMb / Solution.WATER_MOLAR_MASS, temperature, activity());
        waterMb = shift.waterMol() * Solution.WATER_MOLAR_MASS;
        if (!catalyst.isEmpty()) {
            SynthesisModule.setActivity(catalyst, shift.activity());
        }
        temperature = SynGas.reactorStep(temperature, Fires.under(level, worldPosition), shift.heatKJ(), Atmosphere.ambientK(level, worldPosition));
        SynthesisModule.sinter(catalyst, temperature, Sintering.SHIFT_K);
        send(shift.gas());
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(SynthesisModule.SHIFT_CATALYST.get()) || isContainer(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(SynthesisModule.SHIFT_CATALYST.get())) {
            if (install(held)) {
                held.consume(1, player);
                sound(SoundEvents.GRAVEL_PLACE, 1.2F);
            }
        } else {
            Solution content = held(held);
            if (content.solutes().isEmpty() && content.suspended().isEmpty() && content.waterMb() > 0) {
                afterPouring(player, hand, held, content, addWater(content.waterMb()));
                sound(SoundEvents.BUCKET_EMPTY, 1.0F);
            }
        }
        player.displayClientMessage(status(), true);
    }

    /** 潜行空手取出催化剂。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !catalyst.isEmpty()) {
            give(player, catalyst);
            catalyst = ItemStack.EMPTY;
        }
        super.useEmpty(player);
    }

    @Override
    public void dropContents() {
        drop(catalyst);
    }

    @Override
    public Component status() {
        return SynthesisModule.sinterWarning(Component.translatable("message.trtr.shift_converter", com.trtr.knowledge.Senses.heat(this, temperature), Math.round(waterMb),
                Math.round(activity() * 100), Component.translatable(SynGas.shiftWindow(temperature)
                        ? "message.trtr.in_window" : temperature < 600 ? "message.trtr.too_cold" : "message.trtr.too_hot")), catalyst, temperature, Sintering.SHIFT_K);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("buffer", MixtureNbt.write(buffer));
        tag.putDouble("water", waterMb);
        tag.putDouble("temperature", temperature);
        writeStack(tag, "catalyst", catalyst, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer = MixtureNbt.read(tag.getCompound("buffer"));
        waterMb = tag.getDouble("water");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        catalyst = readStack(tag, "catalyst", registries);
    }

    @Override
    public boolean hasCatalyst() {
        return !catalyst.isEmpty();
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
        return 1 - SynGas.REACTOR_LOSS / SynGas.REACTOR_KJ_PER_K;
    }
}
