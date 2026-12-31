package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Solution;
import com.trtr.process.PolymerRules;

/** 橡胶与塑料的查看器条目（docs/046）：每台设备一条代表性工艺，数值从 process.PolymerRules 取。 */
public final class PolymerProcesses {
    public static List<ProcessEntry> all() {
        StackRef latex = StackRef.liquid(Solution.of(250 - 1.25 * PolymerSubstances.LATEX_RUBBER.molarMass() / 0.92,
                Mixture.of(Heat.AMBIENT_K, PolymerSubstances.LATEX_RUBBER, 1.25), Heat.AMBIENT_K));
        return List.of(
                ProcessEntry.of(ProcessCategory.POLYMER, "coagulation")
                        .in(Slot.of(latex)).out("trtr:rubber_coagulum", 1)
                        .cond("coagulate").reaction("latex_coagulation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "vulcanising")
                        .in("trtr:rubber_sheet", 1).in("trtr:crystals", 1).out("trtr:vulcanised_rubber", 1)
                        .cond("vulcanise", Arg.num(PolymerRules.CURE_MIN_K), Arg.num(PolymerRules.CURE_MAX_K),
                                Arg.num(100 * PolymerRules.SOFT_SULFUR_MIN), Arg.num(100 * PolymerRules.SOFT_SULFUR_MAX))
                        .temperature(PolymerRules.CURE_MIN_K).build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "ebonite")
                        .in("trtr:rubber_sheet", 1).in("trtr:crystals", 4).out("trtr:ebonite", 1)
                        .cond("vulcanise_hard", Arg.num(100 * PolymerRules.EBONITE_SULFUR_MIN))
                        .temperature(PolymerRules.CURE_MIN_K).build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "channel_black")
                        .in("trtr:gas_pipe", 1).out("trtr:carbon_black", 1)
                        .cond("channel", Arg.num(100 * PolymerRules.CHANNEL_YIELD)).reaction("channel_black").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "polythene")
                        .in("trtr:gas_compressor", 1).out("trtr:polyethylene", 1)
                        .cond("ldpe", Arg.num(PolymerRules.LDPE_MIN_ATM)).reaction("ethylene_polymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "pvc")
                        .in("trtr:tube_furnace", 1).out("trtr:pvc_resin", 1)
                        .cond("suspension").reaction("vinyl_polymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "buna")
                        .in("trtr:gas_holder", 1).out("trtr:buna_rubber", 1)
                        .cond("buna").reaction("buna_polymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "sbr")
                        .in("trtr:tube_furnace", 1).out("trtr:sbr_rubber", 1)
                        .cond("sbr").reaction("sbr_copolymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "hdpe")
                        .in("trtr:gas_compressor", 1).out("trtr:hdpe", 1)
                        .cond("phillips", Arg.num(PolymerRules.HDPE_MIN_ATM)).reaction("phillips_polymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "ptfe")
                        .in("trtr:tube_furnace", 1).out("trtr:ptfe_resin", 1)
                        .cond("suspension").reaction("tfe_polymerisation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "cable")
                        .in("trtr:overhead_wire", 1).in("trtr:polyethylene", 1).out("trtr:insulated_cable", 1)
                        .cond("extrude", Arg.num(PolymerRules.BARREL_MIN_K)).build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "calendering")
                        .in("trtr:rubber_sheet", 1).in("trtr:cloth", 1).out("trtr:rubberised_fabric", 1)
                        .cond("calender").build(),
                // —— 两种纤维（docs/046 纤维一节）——
                ProcessEntry.of(ProcessCategory.POLYMER, "adipic")
                        .in(Slot.of(StackRef.liquid(Solution.of(250, com.trtr.chem.FluidSubstances.NITRIC_ACID, 2))))
                        .in(Slot.of(StackRef.of("trtr:crystals", 1,
                                Mixture.of(Heat.AMBIENT_K, PolymerSubstances.CYCLOHEXANOL, 1))))
                        .out("trtr:adipic_acid", 1)
                        .cond("nitric_oxidation").reaction("adipic_oxidation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "hmda")
                        .in("trtr:tube_furnace", 1).in("trtr:adipic_acid", 1)
                        .out(Slot.of(StackRef.of("trtr:gas_pipe", 1)))
                        .cond("hmda").reaction("hmda_synthesis").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "nylon")
                        .in("trtr:autoclave", 1).in("trtr:adipic_acid", 2).out("trtr:nylon_chips", 2)
                        .cond("polycondense", Arg.num(PolymerRules.JACKET_K)).reaction("nylon_polycondensation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "melt_spinning")
                        .in("trtr:extruder", 1).in("trtr:nylon_chips", 1).out("trtr:nylon_filament", 2)
                        .cond("spin", Arg.num(PolymerRules.NYLON_SPIN_K)).build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "cold_drawing")
                        .in("trtr:nylon_filament", 1).in("trtr:spindle", 1).out("trtr:nylon_yarn", 1)
                        .cond("draw").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "aramid")
                        .in(Slot.of(StackRef.of("trtr:crystals", 1,
                                Mixture.of(Heat.AMBIENT_K, PolymerSubstances.TEREPHTHALOYL_CHLORIDE, 2))))
                        .in("trtr:phenylenediamine", 2).out("trtr:ppta_resin", 2)
                        .cond("cold_condense").reaction("aramid_polycondensation").build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "solution_spinning")
                        .in("trtr:extruder", 1).in("trtr:ppta_resin", 1)
                        .in(Slot.of(StackRef.liquid(Solution.of(60,
                                Mixture.of(Heat.AMBIENT_K, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 4), Heat.AMBIENT_K))))
                        .out("trtr:aramid_yarn", 4)
                        .cond("spin_acid", Arg.num(PolymerRules.DOPE_ACID_MOL)).build(),
                ProcessEntry.of(ProcessCategory.POLYMER, "weaving")
                        .in("trtr:hand_loom", 1).in("trtr:nylon_yarn", 4).out("trtr:nylon_cloth", 1)
                        .cond("weave").build());
    }

    private PolymerProcesses() {}
}
