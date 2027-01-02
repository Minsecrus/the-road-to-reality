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
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 发电机和电动机共有的：绕组是什么金属、铁芯损耗多大，效率因此是多少。两样都随物品走（组件 {@code trtr:winding}、{@code trtr:core_loss}）。
 * 一样的几台紧挨着，就是把机座接长的一台：按合起来送的功率算容量，越大越省（{@link MachineLosses}）。
 */
public abstract class WoundMachineBlockEntity extends MechanicalBlockEntity {
    /** 空的是没记绕组的旧机器，按电解铜算。 */
    private Composition winding = Composition.EMPTY;
    private double coreLoss = 1;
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
        skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        winding = Composition.CODEC.parse(NbtOps.INSTANCE, tag.getCompound("winding")).result().orElse(Composition.EMPTY);
        coreLoss = tag.contains("core_loss") ? tag.getDouble("core_loss") : 1;
        skin.load(tag);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        winding = input.getOrDefault(ElectricModule.WINDING.get(), Composition.EMPTY);
        coreLoss = input.getOrDefault(ElectricModule.CORE_LOSS.get(), 1.0);
        skin.placed(input.get(ElectricModule.INSULATION_STATE.get()));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!winding.isEmpty()) builder.set(ElectricModule.WINDING.get(), winding);
        if (coreLoss != 1) builder.set(ElectricModule.CORE_LOSS.get(), coreLoss);
        skin.carried().ifPresent(state -> builder.set(ElectricModule.INSULATION_STATE.get(), state));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("winding");
        tag.remove("core_loss");
        tag.remove("insulation_state");
    }
}
