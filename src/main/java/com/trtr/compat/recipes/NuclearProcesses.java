package com.trtr.compat.recipes;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.Uranium;
import com.trtr.process.PileRules;
import com.trtr.radiation.RadiationModule;
import com.trtr.reactor.HeavyWaterCellBlockEntity;
import com.trtr.reactor.ReactorModule;
import java.util.ArrayList;
import java.util.List;

/** 放射性与核电的查看器条目：一堆料在合成格里分成几份、装罐、照相、重水。反应本身在"反应"类别里。 */
final class NuclearProcesses {
    private static Slot heap(Substance substance, double mol) {
        return Slot.of(StackRef.of("trtr:crystals", 1, Mixture.of(Heat.AMBIENT_K, substance, mol)));
    }

    private static ProcessEntry portion(String id, Slot in, String out, int count) {
        return ProcessEntry.of(ProcessCategory.NUCLEAR, id).in(in).out(out, count).cond("portioning").build();
    }

    static List<ProcessEntry> all() {
        List<ProcessEntry> entries = new ArrayList<>();
        entries.add(portion("zinc_sulfide", heap(LeadSilverSubstances.SPHALERITE, 5 * RadiationModule.PHOSPHOR_MOL), "trtr:zinc_sulfide", 5));
        entries.add(portion("silver_nitrate", heap(ElectricSubstances.SILVER_NITRATE, 10 * RadiationModule.SILVER_NITRATE_MOL), "trtr:silver_nitrate", 10));
        entries.add(portion("counter_wire", heap(SynthesisSubstances.TUNGSTEN, 4 * RadiationModule.WIRE_MOL), "trtr:counter_wire", 4));
        entries.add(portion("uranium_pellets", heap(Uranium.URANIUM_DIOXIDE, 4 * PileRules.SLUG_MOL), "trtr:uranium_pellets", 4));
        entries.add(portion("uranium_rod", Slot.of(StackRef.of("trtr:thermite_regulus", 1, Mixture.of(Heat.AMBIENT_K, Uranium.URANIUM, 4 * PileRules.SLUG_MOL))), "trtr:uranium_rod", 4));
        entries.add(portion("fuel_can", Slot.of(StackRef.of("trtr:metal_button", 1, Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ALUMINUM, 10))), "trtr:fuel_can",
                (int) (10 / ReactorModule.CAN_MOL)));
        entries.add(portion("nuclear_graphite", heap(ElectricSubstances.GRAPHITE, 20 * ReactorModule.GRAPHITE_MOL), "trtr:nuclear_graphite", 20));
        entries.add(ProcessEntry.of(ProcessCategory.NUCLEAR, "graphite_purification").in("trtr:graphite_block", 20)
                .out(heap(ElectricSubstances.GRAPHITE, 20 * ReactorModule.GRAPHITE_MOL)).cond("graphite_purification").temperature(1300).reaction("graphite_purification").build());
        entries.add(ProcessEntry.of(ProcessCategory.NUCLEAR, "metal_slug").in("trtr:uranium_rod", 1).in("trtr:fuel_can", 1).out("trtr:metal_fuel_slug", 1).cond("canning").build());
        entries.add(ProcessEntry.of(ProcessCategory.NUCLEAR, "oxide_slug").in("trtr:uranium_pellets", 1).in("trtr:fuel_can", 1).out("trtr:oxide_fuel_slug", 1).cond("canning").build());
        entries.add(ProcessEntry.of(ProcessCategory.NUCLEAR, "tracer").in("trtr:sulfur_capsule", 1).out("trtr:phosphorus_tracer", 1).cond("irradiation").build());
        entries.add(ProcessEntry.of(ProcessCategory.NUCLEAR, "heavy_water").in("minecraft:water_bucket", (int) Math.ceil(HeavyWaterCellBlockEntity.PER_FLASK / 1000))
                .out("trtr:heavy_water_flask", 1).cond("heavy_water").build());
        return entries;
    }

    private NuclearProcesses() {}
}
