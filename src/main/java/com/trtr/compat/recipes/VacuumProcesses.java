package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.vacuum.SinteringBottleBlockEntity;
import com.trtr.vacuum.SwagingMachineBlockEntity;
import com.trtr.vacuum.VacuumModule;
import com.trtr.vacuum.VacuumRules;

/** 电真空（docs/043）的查看器条目：从粉末到丝，从零件到管子。数从设备自己的常量取。 */
final class VacuumProcesses {
    private static Slot metal(String item, Substance metal, double mol) {
        return Slot.of(StackRef.of(item, 1, Mixture.of(Heat.AMBIENT_K, metal, mol)));
    }

    private static ProcessEntry.Builder of(String id) {
        return ProcessEntry.of(ProcessCategory.VACUUM, id);
    }

    private static ProcessEntry.Builder valve(String id, String cathode, boolean grid, String anode, String getter, String bulb) {
        ProcessEntry.Builder entry = of(id).in("trtr:valve_stem", 1);
        if (cathode == null) entry.in(metal("trtr:fine_wire", SynthesisSubstances.TUNGSTEN, VacuumModule.BAR_MOL / SwagingMachineBlockEntity.COILS));
        else entry.in(cathode, 1);
        if (grid) entry.in(metal("trtr:fine_wire", RareMetals.MOLYBDENUM, VacuumModule.BAR_MOL / SwagingMachineBlockEntity.COILS));
        entry.in(anode, 1);
        if (getter != null) entry.in(getter, 1);
        entry.in(bulb, 1).out("trtr:" + id, 1).cond("vacuum_build").cond("vacuum_exhaust", Arg.num(VacuumRules.OVEN_K));
        if (getter == null) entry.cond("vacuum_high", Arg.num(VacuumRules.HIGH_VOLTAGE_PA, 3));
        return entry;
    }

    static List<ProcessEntry> all() {
        String nickel = "trtr:nickel_anode", moly = "trtr:molybdenum_anode", flask = "trtr:glass_flask", coated = "trtr:coated_cathode";
        return List.of(
                of("sintered_bar").in(metal("trtr:pressed_metal_bar", SynthesisSubstances.TUNGSTEN, VacuumModule.BAR_MOL))
                        .out(metal("trtr:sintered_metal_bar", SynthesisSubstances.TUNGSTEN, VacuumModule.BAR_MOL))
                        .cond("vacuum_sinter", Arg.num(SinteringBottleBlockEntity.TUNGSTEN_WATTS / 1000), Arg.num(SinteringBottleBlockEntity.TUNGSTEN_K)).build(),
                of("fine_wire").in(metal("trtr:sintered_metal_bar", SynthesisSubstances.TUNGSTEN, VacuumModule.BAR_MOL)).in("trtr:diamond_die", 1)
                        .out("trtr:fine_wire", SwagingMachineBlockEntity.COILS).cond("vacuum_swage", Arg.num(SwagingMachineBlockEntity.WATTS / 1000)).build(),
                of("valve_stem").in("trtr:glass_tube", 1).in("trtr:seal_wire", 1).out("trtr:valve_stem", 1).cond("vacuum_stem").build(),
                of("tungsten_lamp").in("trtr:tungsten_lamp_blank", 1).out("trtr:tungsten_lamp", 1).cond("vacuum_exhaust", Arg.num(VacuumRules.OVEN_K)).build(),
                of("gas_filled_lamp").in("trtr:gas_lamp_blank", 1).out("trtr:gas_filled_lamp", 1).cond("vacuum_fill").build(),
                of("fluorescent_lamp").in("trtr:fluorescent_blank", 1).out("trtr:fluorescent_lamp", 1).cond("vacuum_argon").build(),
                of("liquid_air").in("trtr:dewar_flask", 1).out("trtr:liquid_air_flask", 1).cond("vacuum_dewar").build(),
                valve("vacuum_diode", coated, false, nickel, "trtr:magnesium_getter", flask).build(),
                valve("triode", coated, true, nickel, "trtr:barium_getter", flask).build(),
                valve("cathode_ray_tube", coated, true, nickel, "trtr:barium_getter", "trtr:screen_flask").build(),
                valve("rectifier_valve", null, false, moly, null, flask).build(),
                valve("power_triode", null, true, moly, null, flask).build(),
                valve("xray_tube", null, false, "trtr:tungsten_target", null, flask).build());
    }

    private VacuumProcesses() {}
}
