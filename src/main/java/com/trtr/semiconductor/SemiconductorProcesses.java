package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.compat.recipes.Arg;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Slot;
import com.trtr.compat.recipes.StackRef;

/** 半导体工艺在配方查看器里的条目：每一步一条，照着做的先后排。 */
public final class SemiconductorProcesses {
    private static Slot crystals(Substance substance, double mol) {
        return Slot.of(StackRef.of("trtr:crystals", 1, Mixture.of(Heat.AMBIENT_K, substance, mol)));
    }

    private static Slot metal(Substance substance, double mol) {
        return Slot.of(StackRef.of("trtr:metal_button", 1, Mixture.of(Heat.AMBIENT_K, substance, mol)));
    }

    private static Slot jar(Solution solution) {
        return Slot.of(StackRef.liquid(solution));
    }

    private static ProcessEntry.Builder entry(String id) {
        return ProcessEntry.of(ProcessCategory.SEMICONDUCTOR, id);
    }

    public static List<ProcessEntry> all() {
        List<ProcessEntry> list = new ArrayList<>();
        list.add(entry("crude_germanium").in(crystals(SemiconductorSubstances.GERMANIUM_DIOXIDE, 0.5)).in(jar(Solution.of(250, FluidSubstances.HYDROCHLORIC_ACID, 2)))
                .out(crystals(SemiconductorSubstances.GERMANIUM_DIOXIDE, 0.5)).cond("ge_still").reaction("germanium_chlorination").build());
        list.add(entry("germanium_tetrachloride").in(crystals(SemiconductorSubstances.GERMANIUM_DIOXIDE, 0.5))
                .out(jar(Solution.of(0, SemiconductorSubstances.GERMANIUM_TETRACHLORIDE, 0.5))).cond("ge_bed").reaction("germanium_chlorination").build());
        list.add(entry("fractionation").in(jar(Solution.of(0, SemiconductorSubstances.TRICHLOROSILANE, 2))).in("trtr:reagent_bottle", 1)
                .out("trtr:trichlorosilane_bottle", 1).out("trtr:germanium_tetrachloride_bottle", 1).cond("fractionation").build());
        list.add(entry("hydrolysis").in("trtr:germanium_tetrachloride_bottle", 1).out("trtr:pure_germanium_dioxide", 1).out("trtr:reagent_bottle", 1)
                .cond("ge_hydrolysis").reaction("germanium_hydrolysis").build());
        list.add(entry("germanium_bar").in("trtr:pure_germanium_dioxide", 2).out("trtr:germanium_bar", 1)
                .cond("ge_reduction", Arg.num(Lab.REDUCTION_K), Arg.num(Lab.SUBLIMING_K), Arg.num(Math.ceil(Semiconductor.GERMANIUM.meltK)))
                .reaction("germanium_reduction").build());
        list.add(entry("zone_refining").in("trtr:germanium_bar", 1).out("trtr:germanium_bar", 1).cond("zone_refining").build());
        list.add(entry("fused_quartz").in("minecraft:sand", 4).out("trtr:fused_quartz", 1)
                .cond("electric_hold", Arg.num(SemiconductorModule.FUSED_QUARTZ_K)).build());
        list.add(entry("trichlorosilane").in(metal(SemiconductorSubstances.SILICON, 10)).out(jar(Solution.of(0, SemiconductorSubstances.TRICHLOROSILANE, 2)))
                .cond("chlorination").reaction("trichlorosilane_synthesis").build());
        list.add(entry("silicon_rod").in("trtr:trichlorosilane_bottle", 3).out("trtr:silicon_rod", 1)
                .cond("siemens", Arg.num(Chlorosilanes.ROD_K)).reaction("siemens_deposition").build());
        list.add(entry("silicon_crystal").in("trtr:silicon_rod", 1).in("trtr:quartz_crucible", 1).in("trtr:silicon_seed", 1).in("trtr:doping_pellet", 4)
                .out("trtr:silicon_crystal", 1).cond("czochralski").build());
        list.add(entry("float_zone").in("trtr:silicon_rod", 1).in("trtr:rf_coil", 1).in("trtr:silicon_seed", 1).out("trtr:silicon_crystal", 1).cond("float_zone").build());
        list.add(entry("wafers").in("trtr:silicon_crystal", 1).in(crystals(LateChemSubstances.SILICON_CARBIDE, 1)).out("trtr:silicon_wafer", 64).cond("wafer_saw").build());
        list.add(entry("polishing").in("trtr:silicon_wafer", 1).in(jar(Solution.of(250, SynthesisSubstances.HYDROFLUORIC_ACID, 2).plusSolute(FluidSubstances.NITRIC_ACID, 1)))
                .out("trtr:silicon_wafer", 1).cond("polishing").reaction("silicon_etching").build());
        list.add(entry("point_contact").in("trtr:germanium_wafer", 1).in("trtr:cat_whisker", 16).in("trtr:transistor_header", 8)
                .out("trtr:point_contact_transistor", 8).cond("bench_n_type").build());
        list.add(entry("crystal_diode").in("trtr:germanium_wafer", 1).in("trtr:cat_whisker", 8).in("trtr:glass_tube", 2)
                .out("trtr:crystal_diode", 8).cond("bench_n_type").build());
        list.add(entry("alloy").in("trtr:germanium_wafer", 1).in(crystals(SemiconductorSubstances.INDIUM, 0.1)).in("trtr:cat_whisker", 16).in("trtr:transistor_header", 8)
                .out("trtr:alloy_transistor", 8).cond("alloying").build());
        list.add(entry("oxidation").in("trtr:silicon_wafer", 1).out("trtr:silicon_wafer", 1).cond("oxidation", Arg.num(Planar.PROCESS_K), Arg.num(Planar.FIELD_OXIDE)).build());
        list.add(entry("lithography").in("trtr:silicon_wafer", 1).in("trtr:photoresist", 1).in("trtr:photomask", 1).out("trtr:silicon_wafer", 1)
                .cond("lithography").reaction("silica_etching").build());
        list.add(entry("diffusion").in("trtr:silicon_wafer", 1).in("trtr:doping_pellet", 1).out("trtr:silicon_wafer", 1).cond("diffusion").build());
        list.add(entry("planar").in("trtr:silicon_wafer", 1).in("trtr:transistor_header", 64).out("trtr:planar_transistor", 64).cond("planar").build());
        list.add(entry("power_diode").in("trtr:silicon_wafer", 1).in("minecraft:copper_ingot", 1).out("trtr:power_diode", 4).cond("power_diode").build());
        list.add(entry("solar_cell").in("trtr:silicon_wafer", 1).in("trtr:cat_whisker", 4).out("trtr:solar_cell", 1).cond("solar_cell").build());
        return list;
    }

    private SemiconductorProcesses() {}
}
