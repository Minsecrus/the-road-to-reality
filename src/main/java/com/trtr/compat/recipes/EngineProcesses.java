package com.trtr.compat.recipes;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import com.trtr.process.EngineRules.Model;
import java.util.List;

/** 内燃机的查看器条目：哪种机器烧什么油，出多少力，一分钟烧多少。数值从 process.EngineRules 取。 */
public final class EngineProcesses {
    public static List<ProcessEntry> all() {
        return List.of(
                entry(Model.GAS_ENGINE, "trtr:gas_engine").in("trtr:gas_pipe", 1).cond("engine_gas").cond("engine_needs").build(),
                oil(Model.PETROL_ENGINE, "trtr:petrol_engine", Oils.OCTANE),
                oil(Model.DIESEL_ENGINE, "trtr:diesel_engine", Oils.HEXADECANE, Oils.DODECANE),
                oil(Model.LORRY, "trtr:lorry", Oils.OCTANE),
                oil(Model.TRACTOR, "trtr:tractor", Oils.HEXADECANE, Oils.DODECANE),
                oil(Model.LOCOMOTIVE, "trtr:motor_locomotive", Oils.HEXADECANE, Oils.DODECANE));
    }

    private static ProcessEntry.Builder entry(Model model, String machine) {
        return ProcessEntry.of(ProcessCategory.ENGINES, model.key()).out(machine, 1)
                .cond("engine_power", Arg.num(model.watts / 1000), Arg.num(model.efficiency * 100));
    }

    private static ProcessEntry oil(Model model, String machine, Substance... fuels) {
        StackRef[] jars = new StackRef[fuels.length];
        for (int i = 0; i < fuels.length; i++) jars[i] = StackRef.liquid(Oils.of(Mixture.of(Heat.AMBIENT_K, fuels[i], 500 * fuels[i].density() / fuels[i].molarMass())));
        Mixture litre = Mixture.of(Heat.AMBIENT_K, fuels[0], 1000 * fuels[0].density() / fuels[0].molarMass());
        return entry(model, machine).in(Slot.of(jars)).cond("engine_minute", Arg.num(model.heatWatts(1) * 60 / Oils.joules(litre) * 1000)).cond("engine_needs").build();
    }

    private EngineProcesses() {}
}
