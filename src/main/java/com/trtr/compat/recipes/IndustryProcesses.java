package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.process.AcidRules;
import com.trtr.process.AmmoniaLoop;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.CementRules;
import com.trtr.process.Coking;
import com.trtr.process.Deacon;
import com.trtr.process.Electrolysis;
import com.trtr.process.ElectricHeat;
import com.trtr.process.MachineTools;
import com.trtr.process.NitreRules;
import com.trtr.process.Rolling;
import com.trtr.process.SodaRules;
import com.trtr.process.Steelmaking;
import com.trtr.process.VanadiumRules;

/**
 * M4 设备的查看器条目（docs/034：028 写成时还没有这些设备）。每台设备一条代表性条目，
 * 数值从各规则类的常量取；比早期类别粗，但每个类别都非空、每个格位都是登记过的物品。
 */
public final class IndustryProcesses {
    private static final String COAL = "minecraft:coal";
    private static final String COKE = "trtr:coke";
    private static final String BAR = "trtr:wrought_iron_bar";

    public static List<ProcessEntry> all() {
        List<ProcessEntry> entries = new ArrayList<>();
        coking(entries);
        blastFurnace(entries);
        steelmaking(entries);
        rolling(entries);
        machineTools(entries);
        acidWorks(entries);
        alkaliWorks(entries);
        cement(entries);
        electrolysis(entries);
        electricHeat(entries);
        synthesis(entries);
        return entries;
    }

    public static Set<ProcessCategory> categories() {
        return Set.of(ProcessCategory.COKING, ProcessCategory.BLAST_FURNACE, ProcessCategory.STEELMAKING,
                ProcessCategory.ROLLING, ProcessCategory.MACHINE_TOOLS, ProcessCategory.ACID_WORKS,
                ProcessCategory.ALKALI_WORKS, ProcessCategory.CEMENT, ProcessCategory.ELECTROLYSIS,
                ProcessCategory.ELECTRIC_HEAT, ProcessCategory.SYNTHESIS);
    }

    private static void coking(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.COKING, "coal_heap").in(COAL, Coking.HEAP_COAL)
                .out(COKE, (int) Math.round(Coking.HEAP_COAL * Coking.Method.HEAP.cokePerCoal()))
                .cond("time_seconds", Arg.num(Coking.HEAP_SECONDS)).cond("coking_covered").build());
        entries.add(ProcessEntry.of(ProcessCategory.COKING, "beehive_oven").in(COAL, Coking.COAL_PER_CELL)
                .out(COKE, (int) Math.round(Coking.COAL_PER_CELL * Coking.Method.BEEHIVE.cokePerCoal()))
                .cond("time_seconds", Arg.num(Coking.COKING_SECONDS)).build());
        entries.add(ProcessEntry.of(ProcessCategory.COKING, "byproduct_oven").in(COAL, Coking.COAL_PER_CELL)
                .out(COKE, (int) Math.round(Coking.COAL_PER_CELL * Coking.Method.BYPRODUCT.cokePerCoal()))
                .out("trtr:coal_tar_pitch", 1)
                .cond("coking_byproducts", Arg.num(Coking.GAS_MOL_PER_COAL), Arg.num(Coking.TAR_MB_PER_COAL),
                        Arg.num(Coking.AMMONIA_MOL_PER_COAL)).build());
    }

    private static void blastFurnace(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.BLAST_FURNACE, "pig_iron")
                .in(COKE, 2).in("trtr:limestone", 1).out("trtr:pig_iron", 1)
                .cond("blast_coke_rate", Arg.num(2.0), Arg.num(1.1))
                .cond("blast_basicity").temperature(1900).build());
    }

    private static void steelmaking(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.STEELMAKING, "puddling").in("trtr:pig_iron", 1).out(BAR, 1)
                .cond("puddle", Arg.num(Steelmaking.PUDDLE_SECONDS_PER_INGOT)).temperature(Steelmaking.PUDDLE_MIN_K).build());
        entries.add(ProcessEntry.of(ProcessCategory.STEELMAKING, "converter").in("trtr:pig_iron", 1).out(BAR, 1)
                .cond("converter_blow").temperature(1900).build());
        entries.add(ProcessEntry.of(ProcessCategory.STEELMAKING, "vanadium_slag").in("trtr:pig_iron", 1).out("trtr:vanadium_slag", 1)
                .cond("vanadium_slag").reaction("vanadium_blow").build());
        entries.add(ProcessEntry.of(ProcessCategory.STEELMAKING, "open_hearth").in("trtr:pig_iron", 1).in(BAR, 1).out(BAR, 2)
                .cond("hearth_slow").temperature(1900).build());
    }

    private static void rolling(List<ProcessEntry> entries) {
        for (Rolling.Product product : Rolling.Product.values()) {
            String out = switch (product) {
                case PLATE -> "trtr:iron_plate";
                case ANGLE -> "trtr:angle_iron";
                case PIPE -> "trtr:cast_iron_pipe";
                case BEAM -> "trtr:i_beam";
                case RAIL -> "trtr:steel_rail";
            };
            entries.add(ProcessEntry.of(ProcessCategory.ROLLING, product.name().toLowerCase(java.util.Locale.ROOT))
                    .in(BAR, product.bars()).out(out, product.count())
                    .cond(product.needsCleanSteel() ? "rolling_clean" : "rolling_hot").temperature(1100).build());
        }
    }

    private static void machineTools(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, "treadle_lathe")
                .in("minecraft:copper_ingot", 1).out("trtr:turned_bushing", 1)
                .cond("machine_seconds", Arg.num(MachineTools.SECONDS)).build());
        entries.add(ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, "boring_mill")
                .in("trtr:rough_cylinder", 1).out("trtr:bored_cylinder", 1)
                .cond("machine_watts", Arg.num(MachineTools.Tool.BORING_MILL.watts())).build());
        entries.add(ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, "grinder")
                .in("trtr:steel_shaft", 1).out("trtr:bearing", 1)
                .cond("machine_watts", Arg.num(MachineTools.Tool.GRINDER.watts())).build());
    }

    private static void acidWorks(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "bell_jar")
                .in("trtr:sulfur", (int) AcidRules.BELL_SULFUR_MOL).in("trtr:saltpeter", 1)
                .out("trtr:crystals", 1)
                .cond("bell_jar", Arg.num(AcidRules.BELL_SECONDS), Arg.num(AcidRules.BELL_ACID_MOL)).build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "lead_chamber")
                .in("trtr:sulfur", 1).in("trtr:saltpeter", 1).out("trtr:crystals", 1)
                .cond("lead_chamber", Arg.num(AcidRules.CHAMBER_ACID_FRACTION * 100)).reaction("lead_chamber").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "contact")
                .in("trtr:sulfur", 1).in("trtr:platinum_net", 1).out("trtr:crystals", 1)
                .cond("contact_window", Arg.num(AcidRules.CONTACT_MIN_K), Arg.num(AcidRules.CONTACT_MAX_K))
                .reaction("contact_oxidation").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_charge")
                .in("trtr:ground_vanadium_slag", 1).in("trtr:soda_ash", 2).out("trtr:vanadium_charge", 1)
                .cond("vanadium_soda").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_roast")
                .in("trtr:vanadium_charge", 1).out("trtr:roasted_vanadium_slag", 1)
                .cond("vanadium_leach").temperature(VanadiumRules.ROAST_K).reaction("vanadium_roasting").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_precipitation")
                .in("trtr:roasted_vanadium_slag", 1).in("trtr:ammonium_sulfate", 1).out("trtr:crystals", 1)
                .cond("vanadium_precipitate").reaction("vanadate_precipitation_sulfate").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_catalyst")
                .in("trtr:crystals", 1).in("trtr:potash", 1).in("trtr:diatomite", 1).out("trtr:vanadium_catalyst", 1)
                .cond("vanadium_catalyst", Arg.num(VanadiumRules.CALCINE_K), Arg.num(VanadiumRules.CATALYST_MOL))
                .reaction("metavanadate_calcination").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "deacon")
                .in("trtr:crystals", 1).out("trtr:crystals", 1)
                .cond("deacon_window", Arg.num(Deacon.MIN_K), Arg.num(Deacon.MAX_K)).reaction("deacon_chlorine").build());
    }

    private static void alkaliWorks(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.ALKALI_WORKS, "nitre_bed")
                .in("trtr:manure", NitreRules.MANURE_ITEMS).in("trtr:wood_ash", NitreRules.ASH_ITEMS)
                .out("trtr:nitre_dirt", NitreRules.DIRT_PER_BED)
                .cond("nitre_bed", Arg.num(NitreRules.RIPEN_TICKS / 24000)).build());
        entries.add(ProcessEntry.of(ProcessCategory.ALKALI_WORKS, "leblanc")
                .in("trtr:salt_cake", 1).in("trtr:limestone", 1).in(COAL, 1).out("trtr:soda_ash", 1)
                .cond("leblanc").reaction("leblanc_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.ALKALI_WORKS, "solvay")
                .in("trtr:salt", 2).in("trtr:limestone", 1).out("trtr:soda_ash", 1)
                .cond("solvay", Arg.num(SodaRules.CARBONATION_MAX_K)).reaction("solvay_carbonation").build());
        entries.add(ProcessEntry.of(ProcessCategory.ALKALI_WORKS, "bleach")
                .in("trtr:slaked_lime", 1).out("trtr:bleaching_powder", 1)
                .cond("bleach", Arg.num(SodaRules.BLEACH_MAX_K)).reaction("bleaching_powder").build());
    }

    private static void cement(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.CEMENT, "clinker")
                .in("trtr:cement_raw_meal", 1).out("trtr:cement_clinker", 1)
                .cond("cement_kiln", Arg.num(CementRules.KILN_WATTS), Arg.num(CementRules.KILN_SECONDS))
                .temperature(1700).reaction("clinker").build());
        entries.add(ProcessEntry.of(ProcessCategory.CEMENT, "concrete")
                .in("trtr:cement", 1).in("minecraft:sand", 2).in("minecraft:gravel", 4)
                .out("trtr:fresh_concrete", 4)
                .cond("concrete_cures", Arg.num(CementRules.HARDEN_TICKS / 20)).build());
    }

    private static void electrolysis(List<ProcessEntry> entries) {
        for (Electrolysis.Process process : Electrolysis.Process.values()) {
            String id = process.name().toLowerCase(java.util.Locale.ROOT);
            entries.add(ProcessEntry.of(ProcessCategory.ELECTROLYSIS, id)
                    .in("trtr:metal_button", 1).out("trtr:metal_button", 1)
                    .cond("cell_energy", Arg.num(process.cellVolts()), Arg.num(process.electronsPerProduct())).build());
        }
    }

    private static void electricHeat(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "slime")
                .in("trtr:anode_slime", 1).out("trtr:metal_button", 1)
                .cond("electric_hold", Arg.num(ElectricHeat.SLIME_HOLD_K)).temperature(ElectricHeat.SLIME_HOLD_K).build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "graphite")
                .in("trtr:green_electrode", 1).out("trtr:graphite_electrode", 1)
                .cond("electric_hold", Arg.num(ElectricHeat.GRAPHITISING_K)).temperature(ElectricHeat.GRAPHITISING_K).build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "carborundum")
                .in("minecraft:sand", 1).in(COKE, 1).out("trtr:crystals", 1)
                .cond("electric_hold", Arg.num(ElectricHeat.CARBORUNDUM_K)).temperature(ElectricHeat.CARBORUNDUM_K)
                .reaction("carborundum").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ferrochrome")
                .in("trtr:graphite_electrode", 1).out("trtr:metal_button", 1)
                .cond("arc_reduce").temperature(2000).reaction("chromite_reduction").build());
        for (String[] alloy : new String[][] {{"ferromanganese", "trtr:pyrolusite_ore", "manganous_reduction"},
                {"ferronickel", "trtr:garnierite_ore", "nickel_reduction"}, {"ferrosilicon", "minecraft:sand", "silica_reduction"}}) {
            entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, alloy[0])
                    .in(alloy[1], 1).out("trtr:metal_button", 1)
                    .cond("arc_reduce").temperature(2000).reaction(alloy[2]).build());
        }
    }

    private static void synthesis(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "ammonia")
                .in(COKE, 1).out("trtr:crystals", 1)
                .cond("haber", Arg.num(com.trtr.chem.SynthesisReactions.HABER_MIN_ATM), Arg.num(AmmoniaLoop.COMPRESSOR_WATTS / 1000))
                .reaction("haber").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "bayer")
                .in("trtr:bauxite", 1).out("trtr:crystals", 1)
                .cond("bayer").reaction("bayer_digestion").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "tungsten")
                .in("trtr:crystals", 1).out("trtr:metal_button", 1)
                .cond("tube_furnace").temperature(1100).reaction("tungsten_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "molybdenum")
                .in("trtr:crushed_ore", 1).out("trtr:metal_button", 1)
                .cond("tube_furnace").temperature(1100).reaction("molybdenum_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "thermite")
                .in("trtr:crystals", 1).out("trtr:thermite_regulus", 1)
                .cond("thermite").reaction("thermite_iron").build());
    }

    private IndustryProcesses() {}
}
