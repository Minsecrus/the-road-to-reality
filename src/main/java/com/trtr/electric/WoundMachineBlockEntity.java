package com.trtr.electric;

import com.trtr.component.Composition;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MachineLosses;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** 发电机和电动机共有的：绕组是什么金属、铁芯损耗多大，效率因此是多少。两样都随物品走（组件 {@code trtr:winding}、{@code trtr:core_loss}）。 */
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

    /** 轴功率与电功率之间剩下的比例。 */
    public double efficiency() {
        return MachineLosses.efficiency(MachineLosses.windingResistance(winding.toMixture()), coreLoss);
    }

    protected String efficiencyPercent() {
        return Long.toString(Math.round(efficiency() * 100));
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
