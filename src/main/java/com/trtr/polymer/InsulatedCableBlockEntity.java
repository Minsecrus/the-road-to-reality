package com.trtr.polymer;

import com.trtr.chem.Mixture;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.DeviceInsulation;
import com.trtr.electric.Insulated;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.Insulation;
import com.trtr.process.PolymerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 绝缘电缆（docs/046）：挤出机给裸线裹上橡胶、聚乙烯或 PVC。电阻、载流和裸线一样；
 * 碰着不再电人，躺在地上、埋在墙里都行。过载烧穿时 PVC 皮放氯化氢——烧电缆的烟是毒的。
 * 天然胶、丁钠胶的皮晒几个月就裂，裂了下雨就漏电；聚乙烯、PVC 不怕晒。
 */
public class InsulatedCableBlockEntity extends ConductorBlockEntity implements Insulated {
    private String insulation = "natural_rubber";
    private DeviceInsulation skin = new DeviceInsulation(Insulation.Kind.RUBBER);

    public InsulatedCableBlockEntity(BlockPos pos, BlockState state) {
        super(PolymerModule.INSULATED_CABLE_ENTITY.get(), pos, state);
    }

    public String insulation() {
        return insulation;
    }

    /** 老到这个份上，皮上看得见细纹。 */
    private static final double CRAZED = 0.4;

    private void wrap(String material) {
        insulation = material;
        skin = new DeviceInsulation(material.equals("pvc") || material.equals("polyethylene") ? Insulation.Kind.PLASTIC : Insulation.Kind.RUBBER);
    }

    @Override
    public DeviceInsulation skin() {
        return skin;
    }

    @Override
    public double leakOhms() {
        return skin.ohms();
    }

    @Override
    public void leaking(double amperes, double earthOhms) {
        super.leaking(amperes, earthOhms);
        skin.earthed(earthOhms);
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        super.work(result, ratio, amperes);
        skin.settled(level, worldPosition, result, amperes / rated());
        int cracks = skin.rules().bare() ? 2 : skin.rules().aged() > CRAZED ? 1 : 0;
        if (getBlockState().getValue(CableBlock.CRACKS) != cracks) level.setBlock(worldPosition, getBlockState().setValue(CableBlock.CRACKS, cracks), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    /** 绝缘皮包着，碰着没事；皮老得裂开，露出铜来，就和裸线一样了。 */
    @Override
    public void shock(Entity entity) {
        if (skin.rules().bare()) super.shock(entity);
    }

    @Override
    public void useEmpty(Player player) {
        super.useEmpty(player);
        if (skin.rules().aged() > CRAZED) player.displayClientMessage(Component.translatable(skin.rules().bare() ? "sense.trtr.insulation.cracked" : "sense.trtr.insulation.crazed"), true);
    }

    /** 过载烧穿：PVC 皮分解放氯化氢，然后照裸线的规矩烧。 */
    @Override
    public void trip(com.trtr.electric.Faults.Cause cause) {
        if (level instanceof net.minecraft.server.level.ServerLevel server && "pvc".equals(insulation)) {
            com.trtr.fluid.Atmosphere.release(server, worldPosition, Mixture.of(600,
                    com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, PolymerRules.CABLE_POLYMER_MOL));
        }
        super.trip(cause);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("insulation", insulation);
        skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("insulation")) wrap(tag.getString("insulation"));
        skin.load(tag);
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        String skin = input.get(PolymerModule.INSULATION.get());
        if (skin != null) wrap(skin);
        this.skin.placed(input.get(com.trtr.electric.ElectricModule.INSULATION_STATE.get()));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(PolymerModule.INSULATION.get(), insulation);
        skin.carried().ifPresent(state -> builder.set(com.trtr.electric.ElectricModule.INSULATION_STATE.get(), state));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("insulation");
        tag.remove("insulation_state");
    }
}
