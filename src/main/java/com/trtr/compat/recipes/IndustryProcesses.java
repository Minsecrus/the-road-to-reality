package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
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
 * M4 设备的查看器条目（028 写成时还没有这些设备）。每台设备一条代表性条目，
 * 数值从各规则类的常量取；晶体、金属、酸碱都带着成分或装在罐里，看得出是什么。
 */
public final class IndustryProcesses {
    private static final String COAL = "minecraft:coal";
    private static final String COKE = "trtr:coke";
    private static final String BAR = "trtr:wrought_iron_bar";

    private static Slot solid(String item, Object... amounts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < amounts.length; i += 2) mixture = mixture.plus((Substance) amounts[i], ((Number) amounts[i + 1]).doubleValue());
        return Slot.of(StackRef.of(item, 1, mixture));
    }

    /** 晶体、粉末：成分决定名字和颜色。 */
    private static Slot crystals(Object... amounts) {
        return solid("trtr:crystals", amounts);
    }

    /** 电解槽、电炉、管式炉出的金属。 */
    private static Slot metal(Object... amounts) {
        return solid("trtr:metal_button", amounts);
    }

    private static Slot ore(Object... amounts) {
        return solid("trtr:ore_chunk", amounts);
    }

    /** 一罐酸、碱液或盐水。 */
    private static Slot liquor(Substance solute, double moles) {
        return Slot.of(StackRef.liquid(Solution.of(500, solute, moles)));
    }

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
                        Arg.num(Coking.AMMONIA_MOL_PER_COAL, 1)).build());
    }

    private static void blastFurnace(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.BLAST_FURNACE, "pig_iron")
                .in(ore(TRTRSubstances.HEMATITE, 5, TRTRSubstances.SILICA, 2)).in(COKE, 2).in("trtr:limestone", 1).out("trtr:pig_iron", 1)
                .cond("blast_coke_rate", Arg.num(2.0, 1), Arg.num(1.1, 1))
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
                case GIRDER -> "trtr:iron_girder";
            };
            entries.add(ProcessEntry.of(ProcessCategory.ROLLING, product.name().toLowerCase(java.util.Locale.ROOT))
                    .in(BAR, product.bars()).out(out, product.count())
                    .cond(product.needsCleanSteel() ? "rolling_clean" : "rolling_hot").temperature(1100).build());
        }
        entries.add(ProcessEntry.of(ProcessCategory.ROLLING, "steel_girder").in(BAR, Rolling.Product.GIRDER.bars()).out("trtr:steel_girder", 1)
                .cond("rolling_clean").temperature(1100).build());
    }

    private static void machineTools(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, "treadle_lathe")
                .in(new Slot(List.of(StackRef.of("minecraft:copper_ingot", 1), StackRef.of("trtr:bronze_ingot", 1), StackRef.of("trtr:brass_ingot", 1))))
                .out("trtr:turned_bushing", 1)
                .cond("machine_seconds", Arg.num(MachineTools.SECONDS)).build());
        machined(entries, "treadle_lathe_screw", BAR, "trtr:crude_lead_screw", MachineTools.Tool.TREADLE_LATHE);
        machined(entries, "screw_lathe", BAR, "trtr:lead_screw", MachineTools.Tool.SCREW_LATHE);
        machined(entries, "screw_lathe_shaft", BAR, "trtr:steel_shaft", MachineTools.Tool.SCREW_LATHE);
        machined(entries, "planer_gear", "trtr:gear_blank", "trtr:cut_gear", MachineTools.Tool.PLANER);
        machined(entries, "planer_frame", "trtr:machine_frame", "trtr:machined_frame", MachineTools.Tool.PLANER);
        machined(entries, "boring_mill", "trtr:rough_cylinder", "trtr:bored_cylinder", MachineTools.Tool.BORING_MILL);
        machined(entries, "boring_mill_cannon", "trtr:cannon_casting", "trtr:cannon_barrel", MachineTools.Tool.BORING_MILL);
        machined(entries, "grinder", "trtr:steel_shaft", "trtr:bearing", MachineTools.Tool.GRINDER);
        machined(entries, "grinder_valve", "trtr:iron_plate", "trtr:valve_gear", MachineTools.Tool.GRINDER);
    }

    /** 铁的零件：切下来的屑是碎铁，一起出来。 */
    private static void machined(List<ProcessEntry> entries, String name, String blank, String part, MachineTools.Tool tool) {
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.MACHINE_TOOLS, name).in(blank, 1).out(part, 1).out("trtr:iron_scrap", 1);
        entries.add((tool.humanPowered() ? entry.cond("machine_seconds", Arg.num(MachineTools.SECONDS)) : entry.cond("machine_watts", Arg.num(tool.watts()))).build());
    }

    private static void acidWorks(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "bell_jar")
                .in("trtr:sulfur", (int) AcidRules.BELL_SULFUR_MOL).in("trtr:saltpeter", 1)
                .out(liquor(FluidSubstances.SULFURIC_ACID, 1))
                .cond("bell_jar", Arg.num(AcidRules.BELL_SECONDS), Arg.num(AcidRules.BELL_ACID_MOL)).build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "lead_chamber")
                .in("trtr:sulfur", 1).in("trtr:saltpeter", 1).out(liquor(FluidSubstances.SULFURIC_ACID, 6))
                .cond("lead_chamber", Arg.num(AcidRules.CHAMBER_ACID_FRACTION * 100)).reaction("lead_chamber").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "contact")
                .in("trtr:sulfur", 1).in(new Slot(List.of(StackRef.of("trtr:platinum_net", 1), StackRef.of("trtr:vanadium_catalyst", 1))))
                .out(liquor(FluidSubstances.SULFURIC_ACID, 10))
                .cond("contact_window", Arg.num(AcidRules.CONTACT_MIN_K), Arg.num(AcidRules.CONTACT_MAX_K))
                .reaction("contact_oxidation").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_charge")
                .in("trtr:ground_vanadium_slag", 1).in("trtr:soda_ash", 2).out("trtr:vanadium_charge", 1)
                .cond("vanadium_soda").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_roast")
                .in("trtr:vanadium_charge", 1).out("trtr:roasted_vanadium_slag", 1)
                .cond("vanadium_leach").temperature(VanadiumRules.ROAST_K).reaction("vanadium_roasting").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_precipitation")
                .in("trtr:roasted_vanadium_slag", 1).in("trtr:ammonium_sulfate", 1).out(crystals(ChemWorksSubstances.AMMONIUM_METAVANADATE, 2))
                .cond("vanadium_precipitate").reaction("vanadate_precipitation_sulfate").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "vanadium_catalyst")
                .in(crystals(ChemWorksSubstances.VANADIUM_PENTOXIDE, VanadiumRules.CATALYST_MOL)).in("trtr:potash", 1).in("trtr:diatomite", 1).out("trtr:vanadium_catalyst", 1)
                .cond("vanadium_catalyst", Arg.num(VanadiumRules.CALCINE_K), Arg.num(VanadiumRules.CATALYST_MOL))
                .reaction("metavanadate_calcination").build());
        entries.add(ProcessEntry.of(ProcessCategory.ACID_WORKS, "deacon")
                .in(crystals(FluidSubstances.CUPRIC_CHLORIDE, 5))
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

    private static ProcessEntry.Builder cell(Electrolysis.Process process, String note) {
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.ELECTROLYSIS, process.name().toLowerCase(java.util.Locale.ROOT));
        entry.cond("machine_kind", Arg.tr("block.trtr." + switch (process) {
            case COPPER_REFINING -> "copper_refining_cell";
            case ZINC_WINNING -> "zinc_electrowinning_cell";
            case WATER_SPLITTING -> "water_electrolyser";
            case DIAPHRAGM -> "diaphragm_cell";
            case MERCURY_CELL -> "mercury_cell";
            case DOWNS -> "downs_cell";
            case MAGNESIUM_CELL -> "magnesium_cell";
            case HALL_HEROULT -> "hall_heroult_cell";
        })).cond(note);
        if (process.operatingK() > 0) entry.cond("cell_molten", Arg.temp(process.operatingK())).temperature(process.operatingK());
        entry.cond("cell_energy", Arg.num(process.cellVolts(), 1), Arg.num(process.electronsPerProduct()));
        if (process.reaction() != null) entry.reaction(process.reaction().id());
        return entry;
    }

    private static void electrolysis(List<ProcessEntry> entries) {
        entries.add(cell(Electrolysis.Process.COPPER_REFINING, "cell_copper").in("trtr:crude_copper", 1).in(liquor(FluidSubstances.COPPER_SULFATE, 1))
                .out("minecraft:copper_ingot", 1).out("trtr:anode_slime", 1).build());
        entries.add(cell(Electrolysis.Process.ZINC_WINNING, "cell_zinc").in(liquor(ElectricSubstances.ZINC_SULFATE, 5))
                .out(metal(ElectricSubstances.ZINC, 10)).build());
        entries.add(cell(Electrolysis.Process.WATER_SPLITTING, "cell_water").in(liquor(FluidSubstances.POTASSIUM_HYDROXIDE, 2)).build());
        entries.add(cell(Electrolysis.Process.DIAPHRAGM, "cell_diaphragm").in(liquor(FluidSubstances.SODIUM_CHLORIDE, 2.5))
                .out(liquor(FluidSubstances.SODIUM_HYDROXIDE, 1.2)).build());
        entries.add(cell(Electrolysis.Process.MERCURY_CELL, "cell_mercury").in(liquor(FluidSubstances.SODIUM_CHLORIDE, 2.5))
                .in(solid("trtr:mercury_flask", ElectricSubstances.MERCURY, 10)).out("trtr:caustic_soda", 1).build());
        entries.add(cell(Electrolysis.Process.DOWNS, "cell_downs").in(crystals(FluidSubstances.SODIUM_CHLORIDE, 6)).in(crystals(FluidSubstances.CALCIUM_CHLORIDE, 4))
                .out(metal(ElectricSubstances.SODIUM, 10)).build());
        entries.add(cell(Electrolysis.Process.MAGNESIUM_CELL, "cell_magnesium").in(crystals(FluidSubstances.MAGNESIUM_CHLORIDE, 8))
                .out(metal(ElectricSubstances.MAGNESIUM, 10)).build());
        entries.add(cell(Electrolysis.Process.HALL_HEROULT, "cell_aluminium").in(crystals(ElectricSubstances.ALUMINA, 5)).in(crystals(ElectricSubstances.CRYOLITE, 5))
                .in("trtr:graphite_electrode", 1).out(metal(ElectricSubstances.ALUMINUM, 10)).build());
    }

    private static void electricHeat(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "slime")
                .in("trtr:anode_slime", 1).out(metal(ElectricSubstances.SILVER, 1)).out(metal(ElectricSubstances.GOLD, 0.2))
                .cond("electric_hold", Arg.num(ElectricHeat.SLIME_HOLD_K)).temperature(ElectricHeat.SLIME_HOLD_K).build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "graphite")
                .in("trtr:green_electrode", 1).out("trtr:graphite_electrode", 1)
                .cond("electric_hold", Arg.num(ElectricHeat.GRAPHITISING_K)).temperature(ElectricHeat.GRAPHITISING_K).build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "carborundum")
                .in("minecraft:sand", 5).in(COKE, 8).out(crystals(LateChemSubstances.SILICON_CARBIDE, 10))
                .cond("electric_hold", Arg.num(ElectricHeat.CARBORUNDUM_K)).temperature(ElectricHeat.CARBORUNDUM_K)
                .reaction("carborundum").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ferrochrome")
                .in(ore(ElectricSubstances.CHROMITE, 5)).in(COKE, 2).out(metal(ElectricSubstances.CHROMIUM, 10, TRTRSubstances.IRON, 5))
                .cond("arc_reduce", Arg.num(2000)).temperature(2000).reaction("chromite_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "phosphorus")
                .in(ore(ElectricSubstances.TRICALCIUM_PHOSPHATE, 4)).in("minecraft:sand", 2).in(COKE, 2).out(crystals(ElectricSubstances.PHOSPHORUS, 2))
                .cond("arc_reduce", Arg.num(1700)).cond("arc_phosphorus").temperature(1700).reaction("phosphorus_furnace").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "carbide")
                .in("trtr:quicklime", 1).in(COKE, 3).out(crystals(com.trtr.mineworks.MineGearChemistry.CALCIUM_CARBIDE, 10))
                .cond("arc_reduce", Arg.num(2400)).temperature(2400).reaction("carbide_formation").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "barium_sulfide")
                .in(ore(LateChemSubstances.BARITE, 8)).in(COKE, 4).out(crystals(LateChemSubstances.BARIUM_SULFIDE, 8))
                .cond("arc_reduce", Arg.num(2000)).temperature(2000).reaction("barite_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ferromanganese")
                .in(ore(ElectricSubstances.PYROLUSITE, 5)).in(COKE, 1).out(metal(ElectricSubstances.MANGANESE, 5))
                .cond("arc_reduce", Arg.num(2000)).temperature(2000).reaction("manganous_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ferronickel")
                .in("trtr:garnierite_ore", 1).in(COKE, 1).out(metal(TRTRSubstances.IRON, 5, ElectricSubstances.NICKEL, 3))
                .cond("arc_reduce", Arg.num(2000)).temperature(2000).reaction("nickel_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ferrosilicon")
                .in("minecraft:sand", 1).in("minecraft:iron_ingot", 1).in(COKE, 2).out(metal(TRTRSubstances.IRON, 10, com.trtr.chem.IronworksChemistry.SILICON, 5))
                .cond("arc_reduce", Arg.num(2000)).temperature(2000).reaction("silica_reduction").build());
    }

    private static void synthesis(List<ProcessEntry> entries) {
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "ammonia")
                .in("trtr:iron_catalyst", 1).out(liquor(FluidSubstances.AMMONIA, 5))
                .cond("haber", Arg.num(com.trtr.chem.SynthesisReactions.HABER_MIN_ATM), Arg.num(AmmoniaLoop.COMPRESSOR_WATTS / 1000))
                .cond("haber_gas").reaction("haber").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "bayer")
                .in("trtr:bauxite", 1).in("trtr:caustic_soda", 1).out(crystals(SynthesisSubstances.GIBBSITE, 10)).out("trtr:red_mud", 1)
                .cond("bayer").reaction("bayer_digestion").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "alumina")
                .in(crystals(SynthesisSubstances.GIBBSITE, 10)).out(crystals(ElectricSubstances.ALUMINA, 5))
                .cond("alumina_kiln").reaction("alumina_calcination").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "tungsten")
                .in(crystals(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 5)).out(metal(SynthesisSubstances.TUNGSTEN, 5))
                .cond("tube_furnace").temperature(1100).reaction("tungsten_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "molybdenum")
                .in("trtr:crushed_ore", 1).out("trtr:metal_button", 1)
                .cond("tube_furnace").temperature(1100).reaction("molybdenum_reduction").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "thermite")
                .in(ore(TRTRSubstances.HEMATITE, 5)).in(metal(ElectricSubstances.ALUMINUM, 10)).out(solid("trtr:thermite_regulus", TRTRSubstances.IRON, 10))
                .cond("thermite").reaction("thermite_iron").build());
        entries.add(ProcessEntry.of(ProcessCategory.SYNTHESIS, "silvering")
                .in("minecraft:glass_pane", 1).in("minecraft:sugar", 1).in("minecraft:stick", 1).in("trtr:glazed_jar", 1)
                .out("trtr:silvered_mirror", 1).cond("silvering").reaction("silver_mirror").build());
    }

    private IndustryProcesses() {}
}
