package com.trtr.electric;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.trtr.component.Composition;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MachineLosses;
import com.trtr.process.Wear;
import com.trtr.upkeep.Fault;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 发电机和电动机共有的：绕组是什么金属、铁芯损耗多大，效率因此是多少。两样都随物品走（组件 {@code trtr:winding}、{@code trtr:core_loss}）。
 * 一样的几台紧挨着，就是把机座接长的一台：按合起来送的功率算容量，越大越省（{@link MachineLosses}）。
 *
 * <p>直流的还有换向器和电刷。电刷是滑动磨损（{@link Wear#brush}），磨短了冒火花，磨到头就断了电。感应电动机的转子里没有接线，
 * 交流发电机只在滑环上送一点励磁电流，这两种都不用换刷子：工厂后来改用交流，少了这桩活也是一个缘故。
 */
public abstract class WoundMachineBlockEntity extends MechanicalBlockEntity {
    /** 空的是没记绕组的旧机器，按电解铜算。 */
    private Composition winding = Composition.EMPTY;
    private double coreLoss = 1;
    private Brushes brushes = Brushes.NEW;
    protected final DeviceInsulation skin = new DeviceInsulation(com.trtr.process.Insulation.Kind.WINDING);

    protected WoundMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public void setWinding(Composition winding) {
        this.winding = winding;
        setChanged();
    }

    /** 转子和定子之间只有大约一毫米的气隙：轴瓦旷过一半多，转子就擦着定子（扫膛）。 */
    @Override
    public double wornOut() {
        return 600;
    }

    // ---- 电刷

    /** 电刷磨掉了几成，是铜丝网扎的还是石墨的。出厂的是铜丝网。 */
    public record Brushes(double worn, boolean carbon) {
        public static final Brushes NEW = new Brushes(0, false);
        public static final com.mojang.serialization.Codec<Brushes> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.create(instance -> instance.group(
                com.mojang.serialization.Codec.DOUBLE.optionalFieldOf("worn", 0.0).forGetter(Brushes::worn),
                com.mojang.serialization.Codec.BOOL.optionalFieldOf("carbon", false).forGetter(Brushes::carbon)).apply(instance, Brushes::new));
    }

    /** 磨到这个份上，弹簧压不紧，换向器上冒火花。 */
    private static final double SPARKS = 0.75;
    private double savedBrushes;

    /** 有换向器、靠电刷接线的直流机器。 */
    protected boolean commutated() {
        return false;
    }

    public Brushes brushes() {
        return brushes;
    }

    public void setBrushes(Brushes brushes) {
        this.brushes = brushes;
        savedBrushes = brushes.worn;
        setChanged();
    }

    /** 电刷磨到头，够不着换向器了：电过不来。 */
    public boolean brushesSpent() {
        return commutated() && brushes.worn >= 1;
    }

    private static boolean isBrush(ItemStack stack) {
        return stack.is(com.trtr.mineworks.MineWorksModule.COPPER_GAUZE_TAG) || stack.is(ElectricModule.GRAPHITE_ELECTRODE.get());
    }

    /** 转了一秒：磨多少看转得多快，带不带电都磨。 */
    protected final void wearBrushes() {
        if (!commutated() || speed() <= 0 || brushes.worn >= 1) return;
        brushes = new Brushes(Math.min(1, brushes.worn + Wear.brush(brushes.carbon) * speed() / ratedSpeed()), brushes.carbon);
        if (brushes.worn - savedBrushes > 0.001) {
            savedBrushes = brushes.worn;
            level.blockEntityChanged(worldPosition);
        }
        if (brushes.worn > SPARKS && level instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, 3, 0.25, 0.1, 0.25, 0.05);
            if (brushes.worn >= 1) level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, 0.4F, 1.6F);
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return commutated() && isBrush(held);
    }

    @Override
    public void use(net.minecraft.world.entity.player.Player player, net.minecraft.world.InteractionHand hand, ItemStack held) {
        boolean carbon = held.is(ElectricModule.GRAPHITE_ELECTRODE.get());
        if (speed() > 0) {
            player.displayClientMessage(Component.translatable("message.trtr.bearing.stop_first"), true);
        } else if (brushes.worn < 0.1 && carbon == brushes.carbon) {
            player.displayClientMessage(Component.translatable("message.trtr.brushes.good"), true);
        } else {
            setBrushes(new Brushes(0, carbon));
            held.consume(1, player);
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.COPPER_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.2F);
            player.displayClientMessage(Component.translatable("message.trtr.brushes." + (carbon ? "carbon" : "copper")), true);
        }
    }

    @Override
    @org.jetbrains.annotations.Nullable
    protected Fault ailment() {
        return com.trtr.upkeep.Serviced.worse(shortBrushes(), skin.due(this, false));
    }

    @org.jetbrains.annotations.Nullable
    private Fault shortBrushes() {
        if (!commutated() || brushes.worn < SPARKS) return null;
        ItemStack alike = new ItemStack(brushes.carbon ? ElectricModule.GRAPHITE_ELECTRODE.get() : com.trtr.mineworks.MineWorksModule.COPPER_GAUZE.get());
        return Fault.of(this, brushesSpent() ? "brushes.gone" : "brushes.sparks", "brushes", brushesSpent() ? Fault.Urgency.STOPPED : Fault.Urgency.BAD,
                speed() > 0 ? Fault.First.STOP : Fault.First.NOTHING, 250, java.util.List.of(new Fault.Spare(WoundMachineBlockEntity::isBrush, alike, 1)), who -> who.click(worldPosition, WoundMachineBlockEntity::isBrush));
    }

    /** 接在状态后面说电刷的那一句；好好的不说。 */
    protected final Component brushNote() {
        return commutated() && brushes.worn > SPARKS ? Component.literal(" · ").append(Component.translatable("sign.trtr.brushes." + (brushesSpent() ? "gone" : "sparks"))) : Component.empty();
    }

    @Override
    public Component status() {
        return super.status().copy().append(brushNote());
    }

    /** 这一台上一秒送过去多少，W。 */
    protected abstract double handled();

    /** 紧挨着连成一台的，连自己在内。 */
    private List<WoundMachineBlockEntity> frame() {
        var component = networkComponent();
        if (component == null || level == null) return List.of(this);
        Map<BlockPos, List<BlockPos>> frames = component.cached("trtr:frames", HashMap::new);
        List<WoundMachineBlockEntity> machines = new ArrayList<>();
        for (BlockPos pos : frames.computeIfAbsent(worldPosition, at -> touching())) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof WoundMachineBlockEntity machine && machine.getBlockState().is(getBlockState().getBlock())) machines.add(machine);
        }
        return machines.isEmpty() ? List.of(this) : machines;
    }

    private List<BlockPos> touching() {
        Set<BlockPos> seen = new LinkedHashSet<>(Set.of(worldPosition));
        Deque<BlockPos> open = new ArrayDeque<>(seen);
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (level.isLoaded(next) && level.getBlockState(next).is(getBlockState().getBlock()) && seen.add(next)) open.add(next);
            }
        }
        return List.copyOf(seen);
    }

    /** 这一台送 watts 的时候，轴功率与电功率之间剩下的比例。 */
    public double efficiency(double watts) {
        double whole = watts;
        for (WoundMachineBlockEntity machine : frame()) if (machine != this) whole += machine.handled();
        return MachineLosses.efficiency(MachineLosses.windingResistance(winding.toMixture()), coreLoss, whole);
    }

    /** 照上一秒那样送的时候。 */
    public double efficiency() {
        return efficiency(handled());
    }

    /** 带着电表的人看得出的：此刻剩几成；几台挨着连成一台的，说连了几台。没在送的时候不说。 */
    protected Component efficiencyNote() {
        int machines = frame().size();
        String percent = String.format(Locale.ROOT, "%.1f", efficiency() * 100);
        return Component.translatable(machines > 1 ? "message.trtr.machine.frame" : "message.trtr.machine.efficiency", percent, machines);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!winding.isEmpty()) tag.put("winding", Composition.CODEC.encodeStart(NbtOps.INSTANCE, winding).getOrThrow());
        if (coreLoss != 1) tag.putDouble("core_loss", coreLoss);
        if (!brushes.equals(Brushes.NEW)) tag.put("brushes", Brushes.CODEC.encodeStart(NbtOps.INSTANCE, brushes).getOrThrow());
        skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        winding = Composition.CODEC.parse(NbtOps.INSTANCE, tag.getCompound("winding")).result().orElse(Composition.EMPTY);
        coreLoss = tag.contains("core_loss") ? tag.getDouble("core_loss") : 1;
        brushes = Brushes.CODEC.parse(NbtOps.INSTANCE, tag.getCompound("brushes")).result().orElse(Brushes.NEW);
        savedBrushes = brushes.worn;
        skin.load(tag);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        winding = input.getOrDefault(ElectricModule.WINDING.get(), Composition.EMPTY);
        coreLoss = input.getOrDefault(ElectricModule.CORE_LOSS.get(), 1.0);
        brushes = input.getOrDefault(ElectricModule.BRUSHES.get(), Brushes.NEW);
        skin.placed(input.get(ElectricModule.INSULATION_STATE.get()));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!winding.isEmpty()) builder.set(ElectricModule.WINDING.get(), winding);
        if (coreLoss != 1) builder.set(ElectricModule.CORE_LOSS.get(), coreLoss);
        if (brushes.worn >= 0.01 || brushes.carbon) builder.set(ElectricModule.BRUSHES.get(), new Brushes(Math.round(brushes.worn * 100) / 100.0, brushes.carbon));
        skin.carried().ifPresent(state -> builder.set(ElectricModule.INSULATION_STATE.get(), state));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("winding");
        tag.remove("core_loss");
        tag.remove("brushes");
        tag.remove("insulation_state");
    }
}
