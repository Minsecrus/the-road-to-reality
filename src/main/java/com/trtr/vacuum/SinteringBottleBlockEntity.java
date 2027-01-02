package com.trtr.vacuum;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.ItemPort;
import com.trtr.network.ElectricSettlement;
import com.trtr.synthesis.GasRouting;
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
 * 自热烧结瓶（Coolidge 1910）：压好的钨条夹在两块水冷铜夹头里，罩上钟罩通氢，拿它自己当电阻丝，
 * 用上千安的电流烧到快化的程度。没有哪种炉子烧得到这个温度，也没有哪种坩埚装得住。
 *
 * <p>电流从机器自带的变压器来，对电网是一个大用电器。断了氢，红热的条马上烧成氧化物，还能还原重来。
 */
public class SinteringBottleBlockEntity extends ElectricBlockEntity implements GasReceiver, ItemPort.Device, com.trtr.measure.Heated, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.HEATER;
    }

    /**
     * 0.6 cm 见方、20 cm 长的钨条，表面 51 cm²，烧到 3200 K 辐射掉 11 kW（ε 0.35）。钼的熔点低，2500 K 就够，3.5 kW。
     */
    public static final double TUNGSTEN_WATTS = 11_000, MOLYBDENUM_WATTS = 3_500;
    public static final double TUNGSTEN_K = 3200, MOLYBDENUM_K = 2500;
    /** 要烧到这个温度的九成（约合熔断电流的九成）才收得紧，不然一锻就散。 */
    private static final double DENSE = 0.9;
    public static final int SECONDS = 45;
    public static final double HYDROGEN_MOL_PER_SECOND = 0.1;
    private static final double HYDROGEN_MOL = 10;
    private static final double OXIDISES_K = 700;

    /** 扩展点：别的导电的压坯也在这里通电烧结（硬质合金刀头）。烧成的样子、要烧到多热、那时要多少瓦。 */
    public record Blank(java.util.function.Supplier<? extends net.minecraft.world.item.Item> green, java.util.function.Supplier<? extends net.minecraft.world.item.Item> fired,
            double kelvin, double watts) {}

    private static final java.util.List<Blank> BLANKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerBlank(Blank blank) {
        BLANKS.add(blank);
    }

    @org.jetbrains.annotations.Nullable
    private static Blank blank(ItemStack stack) {
        for (Blank blank : BLANKS) if (stack.is(blank.green().get())) return blank;
        return null;
    }

    private ItemStack bar = ItemStack.EMPTY;
    private ItemStack done = ItemStack.EMPTY;
    private double hydrogen;
    private double temperature = Heat.AMBIENT_K;
    private int soak;

    public SinteringBottleBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.SINTERING_BOTTLE_ENTITY.get(), pos, state);
    }

    private boolean tungsten() {
        Mixture metal = Compositions.of(bar);
        return metal.amountOf(SynthesisSubstances.TUNGSTEN) >= metal.amountOf(RareMetals.MOLYBDENUM);
    }

    public double temperatureK() { return temperature; }
    public ItemStack bar() { return bar; }
    public ItemStack done() { return done; }

    private double fullK() {
        Blank blank = blank(bar);
        return blank != null ? blank.kelvin() : tungsten() ? TUNGSTEN_K : MOLYBDENUM_K;
    }

    private double fullWatts() {
        Blank blank = blank(bar);
        return blank != null ? blank.watts() : tungsten() ? TUNGSTEN_WATTS : MOLYBDENUM_WATTS;
    }

    /** 几伏、上千安的电只有变压器给得出，所以只吃交流。 */
    @Override
    public boolean accepts(com.trtr.network.ElectricSupply supply) {
        return super.accepts(supply) && supply.alternating();
    }

    /** 没有氢气不通电：操作的人先看出口的氢气火头着没着。 */
    @Override
    public double demandWatts() {
        return bar.isEmpty() || hydrogen < HYDROGEN_MOL_PER_SECOND ? 0 : fullWatts();
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        double watts = demandWatts();
        // The bar radiates what it is given: temperature goes with the fourth root of the power.
        double around = com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
        double target = watts > 0 && ratio > 0 ? Math.max(around, fullK() * Math.pow(ratio, 0.25)) : around;
        temperature += (target - temperature) / 3;
        if (!bar.isEmpty() && temperature > OXIDISES_K) {
            if (hydrogen >= HYDROGEN_MOL_PER_SECOND) {
                hydrogen -= HYDROGEN_MOL_PER_SECOND; // it burns off as a small flame at the outlet
                soak = temperature >= DENSE * fullK() ? soak + 1 : soak;
            } else {
                Blank blank = blank(bar);
                if (blank == null && level instanceof net.minecraft.server.level.ServerLevel server) {
                    com.trtr.integration.ReactionWatch.near(server, worldPosition, tungsten() ? VacuumChemistry.TUNGSTEN_BURNING : VacuumChemistry.MOLYBDENUM_BURNING);
                }
                done = FluidItems.crystals(blank != null ? Compositions.of(bar) : VacuumChemistry.burnt(Compositions.of(bar))); // a blank falls apart into its powder
                bar = ItemStack.EMPTY;
                soak = 0;
                level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        }
        if (soak >= SECONDS && !bar.isEmpty()) {
            Blank blank = blank(bar);
            done = blank != null ? new ItemStack(blank.fired().get()) : Compositions.with(VacuumModule.SINTERED_BAR.get(), Compositions.of(bar));
            bar = ItemStack.EMPTY;
            soak = 0;
        }
        setChanged();
        look();
    }

    private void look() {
        VacuumDeviceBlock.show(this, temperature > 1000 ? 2 : bar.isEmpty() && done.isEmpty() ? 0 : 1);
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double share = gas.amountOf(TRTRSubstances.HYDROGEN);
        double room = HYDROGEN_MOL - hydrogen;
        if (GasRouting.busy(this) || share < 0.98 * gas.totalMoles() || share <= 0 || room <= 1e-6) return gas;
        double part = Math.min(1, room / share);
        hydrogen += share * part;
        setChanged();
        return gas.scaled(1 - part);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!wants(one) || !bar.isEmpty() || !done.isEmpty()) return false;
        if (!simulate) {
            bar = one.copyWithCount(1);
            soak = 0;
            setChanged();
            look();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (max < 1 || done.isEmpty()) return ItemStack.EMPTY;
        ItemStack taken = done.copy();
        if (!simulate) {
            done = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(VacuumModule.PRESSED_BAR.get()) || blank(held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = extractItem(1, false);
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
        } else if (!bar.isEmpty() && temperature < OXIDISES_K && player.isShiftKeyDown()) {
            KnappingMenu.give(player, bar);
            bar = ItemStack.EMPTY;
            soak = 0;
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (!done.isEmpty()) return Component.translatable("message.trtr.sintering.done", done.getHoverName());
        if (bar.isEmpty()) return Component.translatable("message.trtr.sintering.empty", number(hydrogen));
        if (hydrogen < HYDROGEN_MOL_PER_SECOND) return Component.translatable("message.trtr.sintering.no_hydrogen");
        return Component.translatable("message.trtr.sintering.running", com.trtr.knowledge.Senses.heat(this, temperature), Math.round(DENSE * fullK()),
                Math.round(100.0 * soak / SECONDS), number(hydrogen)).append(" · ").append(super.status());
    }

    @Override
    public int analogSignal() {
        return done.isEmpty() ? 0 : 15;
    }

    @Override
    public void dropContents() {
        drop(bar);
        drop(done);
        bar = ItemStack.EMPTY;
        done = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!bar.isEmpty()) tag.put("bar", bar.save(registries));
        if (!done.isEmpty()) tag.put("done", done.save(registries));
        tag.putDouble("hydrogen", hydrogen);
        tag.putDouble("temperature", temperature);
        tag.putInt("soak", soak);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bar = ItemStack.parseOptional(registries, tag.getCompound("bar"));
        done = ItemStack.parseOptional(registries, tag.getCompound("done"));
        hydrogen = tag.getDouble("hydrogen");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        soak = tag.getInt("soak");
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
