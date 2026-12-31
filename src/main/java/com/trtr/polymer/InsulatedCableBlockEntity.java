package com.trtr.polymer;

import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerSubstances;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.process.PolymerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 绝缘电缆（docs/046）：挤出机给裸线裹上橡胶、聚乙烯或 PVC。电阻、载流和裸线一样；
 * 碰着不再电人，躺在地上、埋在墙里都行。过载烧穿时 PVC 皮放氯化氢——烧电缆的烟是毒的。
 */
public class InsulatedCableBlockEntity extends ConductorBlockEntity {
    private String insulation = "natural_rubber";

    public InsulatedCableBlockEntity(BlockPos pos, BlockState state) {
        super(PolymerModule.INSULATED_CABLE_ENTITY.get(), pos, state);
    }

    public String insulation() {
        return insulation;
    }

    /** 绝缘皮包着：碰着没事。 */
    @Override
    public void shock(Entity entity) {}

    /** 过载烧穿：PVC 皮分解放氯化氢，然后照裸线的规矩烧。 */
    @Override
    public void trip() {
        if (level instanceof net.minecraft.server.level.ServerLevel server && "pvc".equals(insulation)) {
            com.trtr.fluid.Atmosphere.release(server, worldPosition, Mixture.of(600,
                    com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, PolymerRules.CABLE_POLYMER_MOL));
        }
        super.trip();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("insulation", insulation);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("insulation")) insulation = tag.getString("insulation");
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        String skin = input.get(PolymerModule.INSULATION.get());
        if (skin != null) insulation = skin;
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(PolymerModule.INSULATION.get(), insulation);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("insulation");
    }

    /** 皮的颜色给客户端染外皮用。 */
    public int skinColour() {
        return switch (insulation) {
            case "pvc" -> PolymerSubstances.PVC.colorTint();
            case "polyethylene" -> PolymerSubstances.POLYETHYLENE.colorTint();
            case "polybutadiene" -> PolymerSubstances.POLYBUTADIENE.colorTint();
            default -> 0x37322c; // 硫化胶布缠的皮：近黑
        };
    }
}
