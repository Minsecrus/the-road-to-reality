package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.OrganicReactions;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.organic.MouldingPressBlockEntity;
import com.trtr.organic.OrganicModule;
import com.trtr.organic.WoodRetortBlockEntity;
import com.trtr.process.Absorption;
import com.trtr.process.Coking;
import com.trtr.process.Fractionation;

/**
 * 煤焦油一章的查看器条目（docs/038，类别 ORGANIC）：副产焦炉的气和焦油、洗油洗苯、甑加精馏柱分馏、
 * 碱洗与结晶、染料、水杨酸、木干馏的甲醇与甲醛、电木、杂酚油防腐。反应本身在"反应"类别里已各列一条；
 * 这里是每台设备做的事。数值一律从 process.Coking / Fractionation / Absorption、各设备的常数和反应条件取，不另抄。
 */
public final class OrganicProcesses {
    /** 甑上通常砌的柱节数（用来算分馏切得多近），为展示选的代表值。 */
    private static final int COLUMN_SECTIONS = 3;

    public static List<ProcessEntry> all() {
        return List.of(
                // 洗油洗苯：焦炉煤气路过装着洗油（杂酚油）的吸收塔，苯、甲苯溶进洗油。
                ProcessEntry.of(ProcessCategory.ORGANIC, "benzene_washing")
                        .in("trtr:gas_holder", 1).in(oil(OrganicSubstances.CREOSOTE, 1))
                        .out(oils(Mixture.of(Heat.AMBIENT_K, OrganicSubstances.CREOSOTE, 1)
                                .plus(OrganicSubstances.BENZENE, Coking.gasPerCoal().amountOf(OrganicSubstances.BENZENE))
                                .plus(OrganicSubstances.TOLUENE, Coking.gasPerCoal().amountOf(OrganicSubstances.TOLUENE))
                                .plus(com.trtr.chem.PolymerSubstances.XYLENE,
                                        Coking.gasPerCoal().amountOf(com.trtr.chem.PolymerSubstances.XYLENE))))
                        .cond("wash_oil", Arg.num(Absorption.WASH_OIL_PICKUP * 100), Arg.num(Absorption.LIGHT_OIL_K))
                        .build(),
                // 甑加精馏柱分馏：轻油、酚和萘的中油、杂酚油、蒽油各切一段，沥青留在釜底。
                ProcessEntry.of(ProcessCategory.ORGANIC, "tar_still")
                        .in(oils(Coking.tarPerCoal().scaled(40)))
                        .out(oil(OrganicSubstances.BENZENE, 1)).out(oil(OrganicSubstances.PHENOL, 1))
                        .out(solid(OrganicSubstances.NAPHTHALENE, OrganicModule.NAPHTHALENE_MOL))
                        .out(oil(OrganicSubstances.CREOSOTE, 1)).out(oil(OrganicSubstances.ANTHRACENE, 1))
                        .out("trtr:coal_tar_pitch", 1)
                        .cond("tar_still", Arg.num(COLUMN_SECTIONS), Arg.num(Fractionation.POT_SMEAR_K),
                                Arg.num(Fractionation.smearK(Fractionation.plates(COLUMN_SECTIONS)), 1),
                                Arg.num(OrganicSubstances.NAPHTHALENE.meltK()))
                        .build(),
                // 碱洗与顶出：焦油酸是酸，碱液洗成酚钠，通二氧化碳又顶出来，细晶在沉降池落底刮成石炭酸。
                ProcessEntry.of(ProcessCategory.ORGANIC, "phenol_extraction")
                        .in(oil(OrganicSubstances.PHENOL, 1)).in("trtr:caustic_soda", 1).in("trtr:gas_pipe", 1)
                        .out("trtr:carbolic_acid", 1)
                        .cond("phenol_extraction")
                        .reaction(OrganicReactions.PHENOL_CAUSTIC.id())
                        .build(),
                // 水杨酸：干酚钠在管式炉里烧热再退火，降温穿过窗口吃下二氧化碳成水杨酸钠，加硫酸游离出水杨酸。
                ProcessEntry.of(ProcessCategory.ORGANIC, "salicylic_acid")
                        .in("trtr:carbolic_acid", 1).in("trtr:gas_pipe", 1)
                        .out("trtr:salicylic_acid", 1)
                        .cond("salicylic_window", Arg.num(OrganicReactions.KOLBE_SCHMITT.condition().minTempK()),
                                Arg.num(OrganicReactions.KOLBE_SCHMITT.condition().maxTempK()))
                        .temperature(OrganicReactions.KOLBE_SCHMITT.condition().minTempK())
                        .reaction(OrganicReactions.KOLBE_SCHMITT.id())
                        .build(),
                // 硝化：混酸把苯硝化成硝基苯，别让它热过 60 ℃。
                reaction("nitrobenzene", OrganicReactions.NITRATION)
                        .in(oil(OrganicSubstances.BENZENE, 1)).out(oil(OrganicSubstances.NITROBENZENE, 1))
                        .cond("dye_nitration", Arg.num(OrganicReactions.NITRATION.condition().maxTempK()))
                        .build(),
                // 贝尚还原：铁屑和一点盐酸把硝基苯还原成苯胺，铁屑先把剩的硫酸吃成绿矾再还原。
                reaction("aniline", OrganicReactions.BECHAMP)
                        .in(oil(OrganicSubstances.NITROBENZENE, 1)).out(oil(OrganicSubstances.ANILINE, 1))
                        .cond("dye_reduction")
                        .build(),
                // 珀金的氧化：冷着用铬酸盐氧化苯胺，苯胺紫沉底，染羊毛和布。
                reaction("mauveine", OrganicReactions.MAUVEINE_OXIDATION)
                        .in(oil(OrganicSubstances.ANILINE, 1)).in("trtr:chrome_salt", 1)
                        .out("trtr:mauveine", 1).out("trtr:mauve_cloth", 1)
                        .cond("dye_oxidation", Arg.num(OrganicReactions.MAUVEINE_OXIDATION.condition().maxTempK()))
                        .build(),
                // 蒽醌：铬酸氧化蒽成蒽醌；蒽不够时萘经五氧化二钒接触氧化成苯酐，再和苯闭环补上。
                reaction("anthraquinone", OrganicReactions.ANTHRAQUINONE_OXIDATION)
                        .in(oil(OrganicSubstances.ANTHRACENE, 1)).in("trtr:chrome_salt", 1)
                        .out(solid(OrganicSubstances.ANTHRAQUINONE, 1))
                        .cond("madder_oxidation",
                                Arg.num(OrganicReactions.PHTHALIC_OXIDATION.condition().minTempK()),
                                Arg.num(OrganicReactions.PHTHALIC_OXIDATION.condition().maxTempK()))
                        .build(),
                // 茜素：蒽醌和烧碱在管式炉里通氧熔融氧化成茜素，明矾媒染才咬得住。
                reaction("alizarin", OrganicReactions.ALIZARIN_FUSION)
                        .in(solid(OrganicSubstances.ANTHRAQUINONE, 1)).in("trtr:caustic_soda", 1)
                        .out("trtr:alizarin", 1).out("trtr:turkey_red_cloth", 1)
                        .cond("madder_fusion")
                        .build(),
                // 木干馏：原木隔绝空气烧，木醋液（甲醇和水）凝进缸，木炭和木焦油留在釜里。
                ProcessEntry.of(ProcessCategory.ORGANIC, "wood_spirit")
                        .in("minecraft:oak_log", WoodRetortBlockEntity.CAPACITY_LOGS)
                        .out("minecraft:charcoal", WoodRetortBlockEntity.CAPACITY_LOGS * com.trtr.process.CharcoalHeap.CHARCOAL_PER_LOG)
                        .out(aqueous(com.trtr.chem.Solution.of(WoodRetortBlockEntity.CAPACITY_LOGS * WoodRetortBlockEntity.LIQUOR_WATER_MB_PER_LOG,
                                Mixture.of(Heat.AMBIENT_K, OrganicSubstances.METHANOL,
                                        WoodRetortBlockEntity.CAPACITY_LOGS * WoodRetortBlockEntity.METHANOL_MOL_PER_LOG)
                                        .plus(com.trtr.chem.PharmaSubstances.ACETIC_ACID,
                                                WoodRetortBlockEntity.CAPACITY_LOGS * WoodRetortBlockEntity.ACETIC_ACID_MOL_PER_LOG),
                                Heat.AMBIENT_K)))
                        .cond("wood_spirit", Arg.num(WoodRetortBlockEntity.CAPACITY_LOGS), Arg.num(WoodRetortBlockEntity.MIN_K),
                                Arg.num(WoodRetortBlockEntity.SECONDS), Arg.num(WoodRetortBlockEntity.METHANOL_MOL_PER_LOG, 1))
                        .build(),
                // 甲醛：甲醇蒸气带空气过银网氧化脱氢，从吸收塔收成福尔马林。
                reaction("formaldehyde", OrganicReactions.FORMOX)
                        .in(aqueous(com.trtr.chem.Solution.of(250, Mixture.of(Heat.AMBIENT_K, OrganicSubstances.METHANOL, 1), Heat.AMBIENT_K)))
                        .out(aqueous(com.trtr.chem.Solution.of(250, Mixture.of(Heat.AMBIENT_K, OrganicSubstances.FORMALDEHYDE, 1), Heat.AMBIENT_K)))
                        .cond("formox", Arg.num(OrganicReactions.FORMOX.condition().minTempK()))
                        .build(),
                // 树脂：酚和福尔马林酸催化缩成线型酚醛，还会熔的中间体。
                reaction("phenolic_resin", OrganicReactions.NOVOLAK)
                        .in("trtr:carbolic_acid", 1)
                        .in(aqueous(com.trtr.chem.Solution.of(250, Mixture.of(Heat.AMBIENT_K, OrganicSubstances.FORMALDEHYDE, 1), Heat.AMBIENT_K)))
                        .out("trtr:bakelite_resin", 1)
                        .cond("resin_condensation")
                        .build(),
                // 热压：蒸汽夹层把平台压在定温上，树脂交联固化成不再熔的电木，瓷瓶顶用的地方它都顶用。
                ProcessEntry.of(ProcessCategory.ORGANIC, "bakelite")
                        .in("trtr:bakelite_resin", MouldingPressBlockEntity.RESIN_PER_SHEET)
                        .out("trtr:bakelite", 1)
                        .cond("press_cure", Arg.num(MouldingPressBlockEntity.JACKET_K), Arg.num(MouldingPressBlockEntity.MIN_K),
                                Arg.num(MouldingPressBlockEntity.RESIN_PER_SHEET), Arg.num(MouldingPressBlockEntity.SECONDS))
                        .build(),
                // 杂酚油防腐：一罐杂酚油点在支柱或棚梁上，倒出一股，木头从此不腐。
                ProcessEntry.of(ProcessCategory.ORGANIC, "creosote_props")
                        .in(oil(OrganicSubstances.CREOSOTE, OrganicModule.CREOSOTE_PER_PROP)).in("trtr:timber_prop", 1)
                        .out("trtr:timber_prop", 1)
                        .cond("creosote_prop", Arg.num(OrganicModule.CREOSOTE_PER_PROP, 2))
                        .build());
    }

    /** 一条在设备里走的反应：带上温度窗口和方程式，玩家的知识够了才看得见数值。 */
    private static ProcessEntry.Builder reaction(String id, Reaction reaction) {
        ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.ORGANIC, id).reaction(reaction.id());
        if (reaction.condition().minTempK() > 0) {
            entry.temperature(reaction.condition().minTempK());
        }
        return entry;
    }

    private static Slot oil(Substance substance, double moles) {
        return Slot.of(StackRef.liquid(Oils.of(Mixture.of(Heat.AMBIENT_K, substance, moles))));
    }

    private static Slot oils(Mixture oil) {
        return Slot.of(StackRef.liquid(Oils.of(oil)));
    }

    private static Slot aqueous(com.trtr.chem.Solution solution) {
        return Slot.of(StackRef.liquid(solution));
    }

    private static Slot solid(Substance substance, double moles) {
        return Slot.of(StackRef.of("trtr:crystals", 1, Mixture.of(Heat.AMBIENT_K, substance, moles)));
    }

    // (viewer temperatures are shown as numbers, like PetroleumProcesses, not gated fire-colour words)
    private OrganicProcesses() {}
}
