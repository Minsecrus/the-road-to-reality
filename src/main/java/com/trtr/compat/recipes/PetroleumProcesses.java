package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumReactions;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Substance;
import com.trtr.process.Fractionation;
import com.trtr.process.FractionatingTower;
import com.trtr.process.PetroleumRules;
import com.trtr.process.PetroleumRules.Character;

/**
 * 石油的查看器条目（docs/039）：钻井和泥浆、井口分离、甑与塔、裂化、加氢脱硫、各馏分的去处。
 * 数值一律从 process.PetroleumRules / Fractionation / FractionatingTower 和反应条件取，不另抄。
 */
public final class PetroleumProcesses {
    public static List<ProcessEntry> all() {
        PetroleumRules.Field field = new PetroleumRules.Field(Character.PARAFFINIC,
                PetroleumRules.PARAFFINIC_GRADIENT, 0.5, 0.02, 0.2);
        return List.of(
                // 钻井：钻杆、钻头、泥浆进，原油出。泥浆压不住就井喷。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "rotary_drilling")
                        .in("trtr:drill_pipe", 1).in("trtr:drill_bit", 1)
                        .in(Slot.of(StackRef.of("minecraft:clay_ball", 4),
                                StackRef.of("trtr:crystals", 1,
                                        Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LateChemSubstances.BARITE, 4))))
                        .out(jar(field.crude(jarMol(field), Heat.AMBIENT_K)))
                        .cond("derrick", Arg.num(PetroleumRules.DERRICK_WATTS / 1000.0),
                                Arg.num(PetroleumRules.SINK_SECONDS_PER_BLOCK))
                        .cond("mud_holds", Arg.num(round2(PetroleumRules.holdingDensity(Character.PARAFFINIC))),
                                Arg.num(round2(PetroleumRules.holdingDensity(Character.GAS_RICH))))
                        .build(),
                // 井口分离：气从顶上走，盐水沉底，油走管道。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "wellhead_separation")
                        .in(Slot.of(StackRef.liquid(produced(field))))
                        .out(jar(field.crude(jarMol(field), Heat.AMBIENT_K)))
                        .out(Slot.of(StackRef.liquid(com.trtr.chem.Solution.of(250,
                                com.trtr.process.geo.GeoSubstances.get("sodium_chloride"), 0.5))))
                        .out("trtr:gas_holder", 1)
                        .cond("separator", Arg.num(PetroleumRules.SEPARATOR_MB_PER_SECOND))
                        .build(),
                // 批式：甑加精馏柱节，一次一个切点（煤焦油工人的接口）。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "batch_still")
                        .in(jar(field.crude(jarMol(field), Heat.AMBIENT_K)))
                        .out(cut(Oils.OCTANE)).out(cut(Oils.DODECANE))
                        .cond("batch_still", Arg.num(Fractionation.POT_SMEAR_K),
                                Arg.num(round1(Fractionation.smearK(Fractionation.plates(3)))))
                        .build(),
                // 连续：塔一次出全部馏分，硫跟着煤油走。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "continuous_column")
                        .in(jar(field.crude(jarMol(field), Heat.AMBIENT_K)))
                        .out(cut(Oils.OCTANE)).out(cut(Oils.DODECANE)).out(cut(Oils.HEXADECANE))
                        .out(cut(PetroleumSubstances.ICOSANE)).out("trtr:asphalt", 1)
                        .cond("column", Arg.num(FractionatingTower.MAX_TRAYS), Arg.num(FractionatingTower.TOP_K))
                        .cond("column_sulfur", Arg.num(PetroleumSubstances.BENZOTHIOPHENE.boilK()),
                                Arg.num(Oils.DODECANE.boilK()))
                        .build(),
                // 热裂化。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "thermal_cracking")
                        .in(cut(Oils.HEXADECANE))
                        .out(cut(Oils.OCTANE)).out("trtr:gas_holder", 1)
                        .cond("cracking", Arg.num(PetroleumReactions.CRACK_HEXADECANE.condition().minTempK()))
                        .temperature(PetroleumReactions.CRACK_HEXADECANE.condition().minTempK())
                        .reaction("cracking_hexadecane")
                        .build(),
                // 催化裂化：烧过的黏土，焦炭糊在上面。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "catalytic_cracking")
                        .in(cut(Oils.HEXADECANE)).in("trtr:grog", 1)
                        .out(cut(Oils.OCTANE)).out("trtr:gas_holder", 1)
                        .out(solid(com.trtr.chem.TRTRSubstances.CARBON, 2))
                        .cond("cracking", Arg.num(PetroleumReactions.CAT_CRACK_HEXADECANE.condition().minTempK()))
                        .cond("cat_coke", Arg.num(com.trtr.petroleum.PetroleumEntities.CrackingStillBlockEntity.COKE_LIMIT))
                        .temperature(PetroleumReactions.CAT_CRACK_HEXADECANE.condition().minTempK())
                        .reaction("cat_cracking_hexadecane")
                        .build(),
                // 加氢脱硫：三份氢领走一份硫。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "hydrotreating")
                        .in(Slot.of(StackRef.liquid(Oils.of(sourKerosene()))))
                        .in("trtr:gas_pipe", 1)
                        .out(cut(Oils.DODECANE)).out("trtr:gas_holder", 1)
                        .cond("hydrotreat", Arg.num(PetroleumReactions.HYDRODESULFURIZATION.condition().minTempK()),
                                Arg.num(hydrogenPerSulfur()))
                        .temperature(PetroleumReactions.HYDRODESULFURIZATION.condition().minTempK())
                        .reaction("hydrodesulfurization")
                        .build(),
                // 罐底：蜡、矿物油、沥青在常温下凝住，空手刮出。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "tank_bottoms")
                        .in(jar(bottoms()))
                        .out("trtr:paraffin_wax", 1).out("trtr:mineral_oil", 1).out("trtr:asphalt", 1)
                        .cond("tank_bottoms", Arg.num(PetroleumSubstances.ICOSANE.meltK()),
                                Arg.num(PetroleumSubstances.PENTACOSANE.meltK()))
                        .build(),
                // 燃油喷嘴：油雾进点着的锅炉。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "oil_firing")
                        .in(cut(Oils.HEXADECANE))
                        .out("trtr:steel_boiler", 1)
                        .cond("burner", Arg.num(PetroleumRules.BURNER_MB_PER_SECOND))
                        .build(),
                // 煤油点灯取暖：含硫的冒黑烟。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "kerosene_burning")
                        .in(cut(Oils.DODECANE))
                        .out(Slot.of(StackRef.of("trtr:kerosene_lamp", 1), StackRef.of("trtr:kerosene_heater", 1)))
                        .cond("kerosene", Arg.num(PetroleumRules.LAMP_MB_PER_MINUTE),
                                Arg.num(PetroleumRules.HEATER_MB_PER_MINUTE),
                                Arg.num(PetroleumRules.LAMP_SULFUR_LIMIT * 100))
                        .build(),
                // 油壶：润滑油进轴承。
                ProcessEntry.of(ProcessCategory.PETROLEUM, "oiling")
                        .in("trtr:oil_can", 1).in(cut(PetroleumSubstances.ICOSANE))
                        .out("trtr:gearbox", 1)
                        .cond("oiled", Arg.num((1 - PetroleumRules.OILED_LOSS_FACTOR) * 100),
                                Arg.num(PetroleumRules.OIL_CAN_USES))
                        .build());
    }

    /** 一罐 250 mB 原油折多少 mol。 */
    private static double jarMol(PetroleumRules.Field field) {
        return 250 / PetroleumRules.crudeMbPerMol(field);
    }

    /** 采出液：油带着盐水。 */
    private static com.trtr.chem.Solution produced(PetroleumRules.Field field) {
        double brine = 250 * field.brineFraction();
        double oil = (250 - brine) / PetroleumRules.crudeMbPerMol(field);
        return com.trtr.chem.Solution.of(brine, field.crude(oil, Heat.AMBIENT_K)
                .plus(com.trtr.process.geo.GeoSubstances.get("sodium_chloride"), brine / 1000 * 2), Heat.AMBIENT_K);
    }

    private static Mixture sourKerosene() {
        return Mixture.of(Heat.AMBIENT_K, Oils.DODECANE, 1.0).plus(PetroleumSubstances.BENZOTHIOPHENE, 0.05);
    }

    private static Mixture bottoms() {
        return Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ICOSANE, 0.7)
                .plus(PetroleumSubstances.PENTACOSANE, 0.5).plus(PetroleumSubstances.BITUMEN, 0.5);
    }

    private static double hydrogenPerSulfur() {
        return PetroleumReactions.HYDRODESULFURIZATION.reactants().get(com.trtr.chem.TRTRSubstances.HYDROGEN);
    }

    /** 一罐 250 mB 的某一段。 */
    private static Slot cut(Substance substance) {
        return Slot.of(StackRef.liquid(Oils.of(Mixture.of(Heat.AMBIENT_K, substance,
                250 * substance.density() / substance.molarMass()))));
    }

    private static Slot jar(Mixture oil) {
        return Slot.of(StackRef.liquid(Oils.of(oil)));
    }

    private static Slot solid(Substance substance, double moles) {
        return Slot.of(StackRef.of("trtr:crystals", 1, Mixture.of(Heat.AMBIENT_K, substance, moles)));
    }

    private static double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }

    private static double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private PetroleumProcesses() {}
}
