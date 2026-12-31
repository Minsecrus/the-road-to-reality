package com.trtr.integration;

import com.trtr.chemworks.ChemWorksModule;
import com.trtr.fluid.ItemPort;
import com.trtr.module.Module;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 管道化里与漏斗有关的一半：给各模块实现了 {@link ItemPort.Device} 的设备登记物品口，
 * 漏斗就能往里添固体料、从下面接走固体成品。液体和气体的口不在这里——它们是方块实体自己实现的
 * {@code fluid.LiquidPort} 与 {@code fluid.GasReceiver}。
 */
@Module
public final class DevicePorts {
    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterCapabilitiesEvent.class, DevicePorts::register);
    }

    private static void register(RegisterCapabilitiesEvent event) {
        port(event, ChemWorksModule.SULFUR_BURNER_ENTITY.get());
        port(event, ChemWorksModule.LEAD_CHAMBER_ENTITY.get());
        port(event, ChemWorksModule.CARBONATING_TOWER_ENTITY.get());
        port(event, ChemWorksModule.BLEACH_CHAMBER_ENTITY.get());
        port(event, com.trtr.fluid.FluidModule.VESSEL.get());
        port(event, com.trtr.synthesis.SynthesisModule.PRODUCER_ENTITY.get());
        port(event, com.trtr.synthesis.SynthesisModule.RETORT_ENTITY.get());
        port(event, com.trtr.synthesis.SynthesisModule.DIGESTER_ENTITY.get());
        port(event, com.trtr.lime.LimeModule.KILN_HEARTH_ENTITY.get());
        // 手充设备的口（docs/014：产线预期连续运转的那几台）
        port(event, ChemWorksModule.BELL_JAR_ENTITY.get());
        port(event, ChemWorksModule.NITRE_BED_ENTITY.get());
        port(event, com.trtr.leadsilver.LeadSilverModule.ZINC_RETORT_ENTITY.get());
        port(event, com.trtr.synthesis.SynthesisModule.BURNER_ENTITY.get());
        port(event, com.trtr.synthesis.SynthesisModule.TUBE_FURNACE_ENTITY.get());
        port(event, com.trtr.electric.ElectricModule.BATTERY_ENTITY.get());
        // 追加（docs/035 收尾轮：矿进去、金属出来的线）：回转窑、电解槽、电炉
        port(event, com.trtr.synthesis.SynthesisModule.KILN_ENTITY.get());
        port(event, com.trtr.electric.ElectricModule.CELL_ENTITY.get());
        port(event, com.trtr.electric.ElectricModule.FURNACE_ENTITY.get());
        port(event, com.trtr.electric.ElectricModule.VACUUM_PUMP_ENTITY.get());
        // 追加（docs/051 制冷）：制冰机，冻好的冰让漏斗接去冰窖
        port(event, com.trtr.cold.ColdModule.ICE_PLANT_ENTITY.get());
    }

    private static <T extends BlockEntity & ItemPort.Device> void port(RegisterCapabilitiesEvent event, BlockEntityType<T> type) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (entity, side) -> new ItemPort(entity));
    }

    private DevicePorts() {}
}
