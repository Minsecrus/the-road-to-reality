package com.trtr.semiconductor;

import static com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_DIOXIDE;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.LiquidPort;
import com.trtr.synthesis.GasRouting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 石英管炉：一根石英管穿过电热丝，料放在管中间，一头通气。温度设得准，装什么就是什么炉子：
 *
 * <pre>
 * 二氧化锗 + 氢   900 K 以上还原成锗粉（过了 1000 K 有两成先升华跑掉），再升到 1211 K 以上化成一根锗条
 * 碎锗           1211 K 以上化成一根锗条
 * 摆了铟珠的锗片   700 K 以上铟化进锗里，越热化得越深
 * 硅片 + 氧或水汽  1100 K 以上长氧化层
 * 硅片 + 掺杂丸    1100 K 以上杂质扩散进去；丸子烧完了接着烧，杂质只往深处走
 * </pre>
 * 气门三档：关、氧、水汽。水汽要管里有水。取片子用空手；漏斗只在有红石信号时取。
 */
public class DiffusionFurnaceBlockEntity extends LabBlockEntity implements GasReceiver, LiquidPort {
    public static final double WATTS = 5000;
    public static final double MIN_K = 700;
    public static final double MAX_K = 1500;
    public static final double STEP_K = 25;
    public static final int MAX_WAFERS = 16;
    /** 一粒掺杂丸当源能顶几秒（炉里的一秒当一分钟）。 */
    public static final int SOURCE_SECONDS = 20;
    private static final double WATER_MB = 1000;
    private static final double REDUCED_PER_SECOND = 0.02;
    private static final double OXYGEN_PER_SECOND = 0.02;

    private ItemStack wafers = ItemStack.EMPTY;
    private ItemStack source = ItemStack.EMPTY;
    private int sourceLeft;
    private double oxide;
    private double metal;
    /** 炉里锗的杂质，浓度 × mol。 */
    private double[] atoms = new double[Dopant.values().length];
    private ItemStack product = ItemStack.EMPTY;
    private Mixture gas = Mixture.empty(Heat.AMBIENT_K);
    private double water;
    private double setpoint = 1200;
    private Planar.Ambient valve = Planar.Ambient.INERT;

    public DiffusionFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.DIFFUSION_FURNACE_ENTITY.get(), pos, state);
    }

    public ItemStack wafers() { return wafers; }
    public ItemStack product() { return product; }
    public double setpoint() { return setpoint; }

    public void setSetpoint(double kelvin) {
        setpoint = Math.max(MIN_K, Math.min(MAX_K, Math.round(kelvin / STEP_K) * STEP_K));
        setChanged();
    }

    public void setValve(Planar.Ambient ambient) {
        valve = ambient;
        setChanged();
    }

    private boolean loaded() {
        return !wafers.isEmpty() || oxide > 1e-6 || metal > 1e-6;
    }

    @Override
    protected double watts() {
        return loaded() ? WATTS * Math.max(0.1, (setpoint - Heat.AMBIENT_K) / (MAX_K - Heat.AMBIENT_K)) : 0;
    }

    @Override
    protected boolean fitted() {
        return !wafers.isEmpty();
    }

    @Override
    public void stepSecond() {
        heat(setpoint);
        if (!wafers.isEmpty()) bake();
        if (oxide > 1e-6 || metal > 1e-6) reduce();
        // The tube is open at the far end: whatever is not used passes through.
        send(gas.scaled(0.2));
        gas = gas.scaled(0.8);
    }

    /** 此刻管里是什么气：档位开着而气没来，就当没开。 */
    private Planar.Ambient ambient() {
        if (valve == Planar.Ambient.OXYGEN && gas.amountOf(TRTRSubstances.OXYGEN) >= OXYGEN_PER_SECOND) {
            gas = gas.plus(TRTRSubstances.OXYGEN, -OXYGEN_PER_SECOND);
            return valve;
        }
        if (valve == Planar.Ambient.STEAM && water >= 1) {
            water -= 1;
            return valve;
        }
        return Planar.Ambient.INERT;
    }

    private void bake() {
        Wafer wafer = Samples.wafer(wafers);
        if (wafer == null) return;
        Wafer next = wafer;
        if (wafer.material() == Semiconductor.GERMANIUM) {
            if (temperature >= Semiconductor.GERMANIUM.meltK) next = wafer.spoilt("melted");
            else if (wafer.work().bead() > 0 && temperature >= Devices.ALLOY_MIN_K) next = wafer.withWork(wafer.work().withBead(2, Math.max(wafer.work().alloyK(), Math.rint(temperature))));
        } else if (temperature >= Planar.PROCESS_K) {
            Dopant dopant = null;
            if (sourceLeft <= 0 && !source.isEmpty()) {
                source.shrink(1);
                sourceLeft = SOURCE_SECONDS;
            }
            if (sourceLeft > 0) {
                sourceLeft--;
                dopant = sourceKind;
            }
            next = Planar.second(wafer, temperature, ambient(), dopant);
            if (!next.layers().isEmpty() && wafer.layers().isEmpty()) SemiconductorModule.milestone(this, "junction");
        }
        if (next != wafer) Samples.put(wafers, next);
    }

    /** 正在烧的那一粒是什么：粒子从堆里拿走以后还要认得。 */
    private Dopant sourceKind;

    private void reduce() {
        if (oxide > 1e-6 && temperature >= Lab.REDUCTION_K) {
            double hydrogen = gas.amountOf(TRTRSubstances.HYDROGEN);
            double mol = Math.min(Math.min(oxide, REDUCED_PER_SECOND), hydrogen / 2);
            if (mol > 1e-9) {
                var settled = SemiconductorReactions.GERMANIUM_REDUCTION.solve(Mixture.of(temperature, GERMANIUM_DIOXIDE, mol).plus(TRTRSubstances.HYDROGEN, 2 * mol));
                double made = settled.output().amountOf(SemiconductorSubstances.GERMANIUM);
                double lost = temperature > Lab.SUBLIMING_K ? Lab.SUBLIMED * made : 0;
                gas = gas.plus(TRTRSubstances.HYDROGEN, -2 * mol);
                oxide -= mol;
                metal += made - lost;
                for (int i = 0; i < atoms.length; i++) atoms[i] *= oxide + metal <= 0 ? 0 : (oxide + metal) / (oxide + metal + lost);
                if (lost > 0) release(GERMANIUM_DIOXIDE, lost); // germanium monoxide, burnt back to white smoke outside
            }
        }
        int cells = (int) Math.floor(metal / Crystal.GERMANIUM_CELL_MOL + 1e-6);
        if (oxide <= 1e-6 && cells >= 2 && product.isEmpty() && temperature > Semiconductor.GERMANIUM.meltK) {
            cells = Math.min(cells, Crystal.LENGTH);
            double[] mean = new double[atoms.length];
            for (int i = 0; i < mean.length; i++) mean[i] = atoms[i] / metal;
            double taken = cells * Crystal.GERMANIUM_CELL_MOL;
            for (int i = 0; i < mean.length; i++) atoms[i] = mean[i] * (metal - taken);
            metal -= taken;
            product = SemiconductorModule.stack(Crystal.even(Semiconductor.GERMANIUM, Trace.of(mean), cells));
            sound(net.minecraft.sounds.SoundEvents.LAVA_EXTINGUISH, 1.6F);
            setChanged();
        }
    }

    @Override
    public Mixture receiveGas(Mixture incoming) {
        if (GasRouting.busy(this)) return incoming;
        Mixture[] result = accept(gas, incoming, BUFFER_MOL);
        gas = result[0];
        setChanged();
        return result[1];
    }

    private static double oxideIn(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        double amount = mixture.amountOf(GERMANIUM_DIOXIDE);
        return amount >= 0.9 * mixture.totalMoles() ? amount : 0;
    }

    @Override
    protected boolean takes(ItemStack held) {
        Crystal crystal = Samples.crystal(held);
        return held.has(Samples.WAFER.get()) || held.is(SemiconductorModule.DOPING_PELLET.get()) || oxideIn(held) > 0 || isContainer(held)
                || crystal != null && crystal.material() == Semiconductor.GERMANIUM;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (one.has(Samples.WAFER.get())) {
            if (oxide > 0 || metal > 1e-6 || wafers.getCount() >= MAX_WAFERS
                    || !wafers.isEmpty() && !ItemStack.isSameItemSameComponents(wafers, one)) return false;
            if (!simulate) {
                if (wafers.isEmpty()) wafers = one.copyWithCount(1);
                else wafers.grow(1);
            }
        } else if (one.is(SemiconductorModule.DOPING_PELLET.get())) {
            if (source.getCount() >= MAX_WAFERS || !source.isEmpty() && !ItemStack.isSameItemSameComponents(source, one)) return false;
            if (!simulate) {
                if (source.isEmpty()) source = one.copyWithCount(1);
                else source.grow(1);
                sourceKind = one.get(SemiconductorModule.DOPANT.get());
            }
        } else {
            double mol = oxideIn(one);
            Crystal crystal = mol > 0 ? null : Samples.crystal(one);
            boolean germanium = crystal != null && crystal.material() == Semiconductor.GERMANIUM;
            double added = germanium ? crystal.length() * Crystal.GERMANIUM_CELL_MOL : mol;
            if (added <= 0 || !wafers.isEmpty() || oxide + metal + added > 2 + 1e-6) return false;
            if (!simulate) {
                Trace trace = germanium ? crystal.mean() : one.getOrDefault(SemiconductorModule.TRACE.get(), Crystal.CRUDE_GERMANIUM);
                for (Dopant dopant : Dopant.values()) atoms[dopant.ordinal()] += trace.of(dopant) * added;
                if (germanium) metal += added;
                else oxide += added;
            }
        }
        if (!simulate) setChanged();
        return true;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (isContainer(held)) {
            Solution content = held(held);
            if (!content.isEmpty()) afterPouring(player, hand, held, content, fill(content));
            player.displayClientMessage(status(), true);
            return;
        }
        super.use(player, hand, held);
    }

    public ItemStack takeWafers() {
        ItemStack taken = wafers;
        wafers = ItemStack.EMPTY;
        setChanged();
        return taken;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (max <= 0) return ItemStack.EMPTY;
        if (!product.isEmpty()) {
            ItemStack taken = product.copy();
            if (!simulate) {
                product = ItemStack.EMPTY;
                setChanged();
            }
            return taken;
        }
        if (wafers.isEmpty() || level == null || !level.hasNeighborSignal(worldPosition)) return ItemStack.EMPTY;
        if (simulate) return wafers.copyWithCount(Math.min(max, wafers.getCount()));
        ItemStack taken = wafers.split(max);
        setChanged();
        return taken;
    }

    @Override
    public void useEmpty(Player player) {
        if (!product.isEmpty()) {
            give(player, product);
            product = ItemStack.EMPTY;
        } else if (!wafers.isEmpty()) {
            give(player, takeWafers());
        }
        super.useEmpty(player);
    }

    @Override
    protected boolean touch(Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return false;
        if (hit.getDirection() == Direction.UP) valve = Planar.Ambient.values()[(valve.ordinal() + 1) % Planar.Ambient.values().length];
        else setSetpoint(setpoint + (rightHalf(hit) ? STEP_K : -STEP_K));
        player.displayClientMessage(status(), true);
        return true;
    }

    @Override
    public int analogSignal() {
        return (int) Math.max(0, Math.min(15, Math.round(15 * (temperature - Heat.AMBIENT_K) / (MAX_K - Heat.AMBIENT_K))));
    }

    // —— 液口：水汽用的清水 ——

    @Override
    public double freeMb() {
        return WATER_MB - water;
    }

    @Override
    public double fill(Solution incoming) {
        if (!incoming.solutes().isEmpty() || !incoming.suspended().isEmpty()) return 0;
        double taken = Math.min(incoming.waterMb(), freeMb());
        water += taken;
        setChanged();
        return taken;
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.diffusion_furnace", kelvin(temperature), kelvin(setpoint),
                Component.translatable("message.trtr.diffusion_furnace." + valve.name().toLowerCase(java.util.Locale.ROOT)));
        if (valve == Planar.Ambient.OXYGEN && gas.amountOf(TRTRSubstances.OXYGEN) < OXYGEN_PER_SECOND
                || valve == Planar.Ambient.STEAM && water < 1) text.append(" · ").append(Component.translatable("message.trtr.diffusion_furnace.no_gas"));
        if (oxide > 1e-3) {
            text.append(" · ").append(Component.translatable("message.trtr.diffusion_furnace.oxide", String.format(java.util.Locale.ROOT, "%.2f", oxide)));
            if (gas.amountOf(TRTRSubstances.HYDROGEN) < 0.01) text.append(" · ").append(Component.translatable("message.trtr.siemens_no_hydrogen"));
        } else if (metal > 1e-3) {
            text.append(" · ").append(Component.translatable("message.trtr.diffusion_furnace.metal", String.format(java.util.Locale.ROOT, "%.2f", metal)));
        }
        if (sourceLeft > 0 || !source.isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.diffusion_furnace.source", source.getCount() * SOURCE_SECONDS + sourceLeft));
        }
        if (!wafers.isEmpty()) text.append(" · ").append(SemiconductorTooltips.stage(Samples.wafer(wafers)));
        return text;
    }

    @Override
    public void dropContents() {
        drop(wafers);
        drop(source);
        drop(product);
        if (oxide > 0.001) drop(com.trtr.fluid.FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, GERMANIUM_DIOXIDE, oxide)));
        if (metal > 0.001) drop(com.trtr.electric.ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.GERMANIUM, metal)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeStack(tag, "wafers", wafers, registries);
        writeStack(tag, "source", source, registries);
        writeStack(tag, "product", product, registries);
        tag.putInt("source_left", sourceLeft);
        if (sourceKind != null) tag.putInt("source_kind", sourceKind.ordinal());
        tag.putDouble("oxide", oxide);
        tag.putDouble("metal", metal);
        CompoundTag dirt = new CompoundTag();
        for (Dopant dopant : Dopant.values()) dirt.putDouble(dopant.id(), atoms[dopant.ordinal()]);
        tag.put("atoms", dirt);
        tag.put("gas", MixtureNbt.write(gas));
        tag.putDouble("water", water);
        tag.putDouble("setpoint", setpoint);
        tag.putInt("valve", valve.ordinal());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wafers = readStack(tag, "wafers", registries);
        source = readStack(tag, "source", registries);
        product = readStack(tag, "product", registries);
        sourceLeft = tag.getInt("source_left");
        sourceKind = tag.contains("source_kind") ? Dopant.values()[Math.floorMod(tag.getInt("source_kind"), Dopant.values().length)] : null;
        oxide = tag.getDouble("oxide");
        metal = tag.getDouble("metal");
        for (Dopant dopant : Dopant.values()) atoms[dopant.ordinal()] = tag.getCompound("atoms").getDouble(dopant.id());
        gas = MixtureNbt.read(tag.getCompound("gas"));
        water = tag.getDouble("water");
        setpoint = tag.contains("setpoint") ? tag.getDouble("setpoint") : 1200;
        valve = Planar.Ambient.values()[Math.floorMod(tag.getInt("valve"), Planar.Ambient.values().length)];
    }
}
