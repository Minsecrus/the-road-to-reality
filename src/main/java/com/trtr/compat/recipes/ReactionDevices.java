package com.trtr.compat.recipes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 由设备自己的规则推进、不在各炉反应表里的反应：在哪台设备里做（"反应"类别的发生地）。
 * 值是方块或物品的语言键，或 compat.trtr.site.&lt;键&gt;。{@link PureProcesses#reactionSites} 能查到的不写在这里。
 */
final class ReactionDevices {
    private static final Map<String, List<String>> PLACES = new HashMap<>();

    static {
        at("block.trtr.bloomery_tap_hole", "wustite_reduction", "slag_decarburization", "fayalite_formation", "fayalite_fluxing", "direct_reduction",
                "manganese_reduction");
        at("block.trtr.blast_furnace_hearth", "iron_reduction", "co_formation", "hematite_to_magnetite", "magnetite_to_wustite", "wustite_reduction",
                "direct_reduction", "phosphorus_reduction", "silica_reduction", "manganous_reduction", "vanadium_reduction", "slag_desulfurization");
        at("block.trtr.acid_converter", "silicon_blow", "manganese_blow", "vanadium_blow", "iron_blow", "manganese_deoxidation");
        at("block.trtr.basic_converter", "silicon_blow", "manganese_blow", "vanadium_blow", "iron_blow", "phosphorus_blow", "phosphate_slag", "manganese_deoxidation");
        at("block.trtr.kiln_hearth", "salt_glazing");
        at("block.trtr.kiln", "hematite_to_magnetite", "goethite_dehydration", "siderite_decomposition", "wustite_roasting", "magnetite_roasting", "phosphorus_roasting",
                "leblanc_reduction", "leblanc_exchange", "bicarbonate_calcination", "chloroplatinate_ignition",
                "vanadium_roasting", "metavanadate_calcination", "chromite_roasting");
        at("item.trtr.carburising_box", "carburization");
        at("block.trtr.zinc_retort", "zinc_reduction", "cinnabar_roasting", "pyrite_decomposition", "vitriol_distillation");
        at("block.trtr.weathering_bed", "pyrite_weathering", "chalcopyrite_weathering");
        at("block.trtr.sulfur_burner", "sulfur_combustion");
        at("block.trtr.lead_chamber", "chamber_oxidation", "nitric_oxide_oxidation");
        at("block.trtr.contact_converter", "contact_oxidation");
        at("block.trtr.lead_retort", "salt_cake_second", "hydrofluoric_from_fluorite");
        at("block.trtr.carbonating_tower", "solvay_carbonation");
        at("block.trtr.bleach_chamber", "bleaching_powder");
        at("block.trtr.drill_hole", "black_powder");
        at("block.trtr.gas_producer", "water_gas");
        at("block.trtr.shift_converter", "water_gas_shift");
        at("block.trtr.ammonia_converter", "haber");
        at("block.trtr.ammonia_burner", "ammonia_oxidation");
        at("block.trtr.bayer_digester", "bayer_digestion");
        at("block.trtr.rotary_kiln", "alumina_calcination");
        at("block.trtr.tube_furnace", "tungsten_reduction", "wolframite_reduction", "molybdenum_reduction", "brin_process", "uranium_trioxide_reduction", "graphite_purification",
                "kolbe_schmitt", "methanol_oxidation", "alizarin_fusion", "phthalic_oxidation", "acetic_cracking", "acetic_decarboxylation", "chlorosulfonic_formation", "sulfanilamide_chlorosulfonation");
        at("block.trtr.fermenter", "penicillin_fermentation", "starch_respiration");
        at("block.trtr.thermite_pot", "thermite_iron", "thermite_chromium", "thermite_manganese", "thermite_chromite", "thermite_vanadium", "uranium_metal_reduction");
        at("block.trtr.water_electrolyser", "water_electrolysis");
        at("block.trtr.diaphragm_cell", "chlor_alkali");
        at("block.trtr.mercury_cell", "chlor_alkali");
        at("block.trtr.hall_heroult_cell", "hall_heroult");
        at("block.trtr.downs_cell", "downs_sodium");
        at("block.trtr.magnesium_cell", "magnesium_electrolysis");
        at("block.trtr.zinc_electrowinning_cell", "zinc_electrowinning");
        at("block.trtr.plating_bath", "copper_plating", "nickel_plating", "silver_plating", "gold_plating");
        at("block.trtr.arc_furnace", "chromite_reduction", "pyrolusite_decomposition", "manganous_reduction", "silica_reduction", "nickel_reduction",
                "garnierite_roasting", "goethite_dehydration", "siderite_decomposition", "hematite_carbothermal", "magnetite_carbon_reduction",
                "direct_reduction", "phosphorus_furnace", "barite_reduction", "carbide_formation", "silicon_blow", "iron_blow", "chromium_blow", "manganese_deoxidation",
                "phosphate_slag", "slag_desulfurization");
        at("block.trtr.resistance_furnace", "carborundum", "selenide_roasting");
        at("block.trtr.deacon_reactor", "deacon_chlorine");
        at("block.trtr.carbide_lamp", "acetylene_generation", "acetylene_combustion");
        at("compat.trtr.site.silvering", "silver_mirror");
        at("block.trtr.bulk_pile", "lime_slaking", "carbon_combustion", "pyrite_roasting");
        at("block.trtr.kiln", "tungstic_calcination");
        at("block.trtr.tube_furnace", "thorium_nitrate_calcination", "tungsten_carburisation");
        at("block.trtr.sintering_bottle", "tungsten_burning", "molybdenum_burning");
        at("block.trtr.kiln", "diuranate_calcination", "uranium_peroxide_calcination");
        at("compat.trtr.site.mine", "firedamp_combustion", "firedamp_afterdamp");
        at("block.trtr.cracking_still", "cracking_hexadecane", "cracking_icosane", "cracking_pentacosane",
                "cat_cracking_hexadecane", "cat_cracking_icosane", "coking_bitumen");
        at("block.trtr.hydrotreater", "hydrodesulfurization");
        at("block.trtr.neutralization_pond", "mercury_fixation");
        at("compat.trtr.site.waste_heap", "sulfide_waste_weathering");
        at("compat.trtr.site.vessel", "caustic_carbonation", "nitric_absorption", "ammonium_nitrate_formation", "bayer_precipitation", "cryolite_synthesis",
                "gold_in_aqua_regia", "platinum_in_aqua_regia", "chloroplatinate_precipitation", "cupric_chloride_from_oxide",
                "barium_carbonate_metathesis", "barium_peroxide_acid", "silver_in_nitric", "tungstate_liquor", "calcium_tungstate_precipitation",
                "copper_etching", "rust_in_hydrochloric", "etchant_revived", "etchant_stripped");
        at("compat.trtr.site.vessel", "germanium_chlorination", "germanium_hydrolysis", "indium_leaching", "gallium_leaching", "zinc_oxide_chlorination",
                "indium_cementation", "gallium_cementation", "boric_acid_formation", "trichlorosilane_hydrolysis", "tetrachloride_hydrolysis");
        at("block.trtr.multiple_hearth_roaster", "germanium_roasting", "indium_roasting", "gallium_roasting");
        at("block.trtr.chlorination_bed", "germanium_chlorination", "zinc_oxide_chlorination", "trichlorosilane_synthesis", "tetrachloride_synthesis", "tetrachloride_hydrogenation");
        at("block.trtr.siemens_reactor", "siemens_deposition", "siemens_side");
        at("block.trtr.diffusion_furnace", "germanium_reduction");
        at("block.trtr.etching_sink", "silicon_etching", "germanium_etching", "silica_etching", "germanium_hydrolysis");
        // 聚合物（docs/046）
        at("compat.trtr.site.vessel", "detinning");
        // 制皂（docs/020）：炻缸里煮，火候和时间由 process.Saponification 推进
        at("compat.trtr.site.vessel", "saponify_tallow_soda", "saponify_lard_soda", "saponify_oil_soda",
                "saponify_tallow_potash", "saponify_lard_potash", "saponify_oil_potash");
        at("compat.trtr.site.vessel", "latex_coagulation");
        at("block.trtr.autoclave", "buna_polymerisation", "ethylene_polymerisation", "ethylene_runaway",
                "vinyl_polymerisation", "tfe_polymerisation", "sbr_copolymerisation", "phillips_polymerisation",
                "nylon_polycondensation");
        at("block.trtr.tube_furnace", "mercuric_chloride_synthesis", "vinyl_chloride_synthesis",
                "methane_chlorination", "chloroform_fluorination", "r22_pyrolysis",
                "aluminum_chloride_synthesis", "ethylbenzene_synthesis", "styrene_dehydrogenation",
                "phenol_hydrogenation", "hmda_synthesis", "tpc_chlorination");
        at("compat.trtr.site.vessel", "adipic_oxidation", "tpa_oxidation", "benzene_dinitration",
                "ppd_reduction", "aramid_polycondensation");
        at("block.trtr.soot_channel", "channel_black");
        at("block.trtr.extruder", "pvc_decomposition");
    }

    private static void at(String place, String... reactions) {
        for (String reaction : reactions) PLACES.computeIfAbsent(reaction, key -> new java.util.ArrayList<>()).add(place);
    }

    static List<String> of(String reactionId) {
        return PLACES.getOrDefault(reactionId, List.of());
    }

    private ReactionDevices() {}
}
