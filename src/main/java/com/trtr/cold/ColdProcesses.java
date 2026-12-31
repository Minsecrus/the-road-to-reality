package com.trtr.cold;

import java.util.ArrayList;
import java.util.List;

import com.trtr.compat.recipes.Arg;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.process.Refrigeration;

/** 制冷（docs/051）在配方查看器里的条目：回路怎么搭、一台机组出多少冷、冷了之后什么变慢。 */
public final class ColdProcesses {
    private static double cop(Refrigeration.Setting setting) {
        return Refrigeration.cop(Refrigeration.Refrigerant.AMMONIA, setting.evaporatingK(), Refrigeration.WATER_COOLED_K);
    }

    public static List<ProcessEntry> all() {
        List<ProcessEntry> entries = new ArrayList<>();
        entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "cycle")
                .in("trtr:ammonia_compressor", 1).in("trtr:refrigerant_condenser", 1)
                .in("trtr:expansion_valve", 1).in("trtr:evaporator_coil", 1)
                .cond("cold_cycle", Arg.num(Refrigeration.COMPRESSOR_WATTS / 1000, 0), Arg.num(Refrigeration.CHARGE_MOL))
                .cond("cold_condenser", Arg.num(Refrigeration.WATER_COOLED_K), Arg.num(Refrigeration.AIR_COOLED_K),
                        Arg.num(Refrigeration.SEALED_K))
                .build());
        for (Refrigeration.Refrigerant refrigerant : Refrigeration.Refrigerant.values()) {
            entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "charge_" + refrigerant.key())
                    .in("trtr:gas_holder", 1).out("trtr:ammonia_compressor", 1)
                    .cond("cold_charge", Arg.tr("message.trtr.refrigerant." + refrigerant.key()),
                            Arg.num(Refrigeration.CHARGE_MOL), Arg.num(100 * Refrigeration.CHARGE_PURITY))
                    .cond("cold_efficiency", Arg.num(100 * refrigerant.carnotFraction()), Arg.num(refrigerant.criticalK()))
                    .build());
        }
        for (Refrigeration.Setting setting : Refrigeration.Setting.values()) {
            entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "setting_" + setting.key())
                    .in("trtr:expansion_valve", 1).in("trtr:evaporator_coil", 1)
                    .cond("cold_setting", Arg.tr("message.trtr.cold_setting." + setting.key()),
                            Arg.num(setting.evaporatingK()), Arg.num(cop(setting), 2),
                            Arg.num(cop(setting) * Refrigeration.COMPRESSOR_WATTS / 1000, 0))
                    .temperature(setting.evaporatingK()).build());
        }
        entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "cold_store")
                .in("trtr:evaporator_coil", 1).in("trtr:insulating_panel", 8).out("trtr:refrigerator", 1)
                .cond("cold_leak", Arg.num(Refrigeration.U_INSULATED, 2), Arg.num(Refrigeration.U_PLAIN, 1))
                .cond("cold_keeps", Arg.num(Refrigeration.spoilageFactor(277), 1), Arg.num(Refrigeration.spoilageFactor(255), 0))
                .build());
        entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "ice")
                .in("trtr:ice_plant", 1).out("minecraft:ice", 1)
                .cond("cold_ice", Arg.num(Refrigeration.ICE_CAN_KG, 1), Arg.num(Refrigeration.ICE_CAN_MB),
                        Arg.num(Refrigeration.iceCanJoules(com.trtr.chem.Heat.AMBIENT_K) / 1e6, 1))
                .build());
        entries.add(ProcessEntry.of(ProcessCategory.REFRIGERATION, "jacket")
                .in("trtr:evaporator_coil", 1).in("trtr:crystallising_pond", 1)
                .cond("cold_jacket", Arg.num(Refrigeration.JACKET_WATTS / 1000, 1))
                .build());
        return entries;
    }

    private ColdProcesses() {}
}
