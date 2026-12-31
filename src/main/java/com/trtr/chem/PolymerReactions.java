package com.trtr.chem;

import static com.trtr.chem.PolymerSubstances.*;

import java.util.ArrayList;
import java.util.List;

/**
 * 橡胶与塑料的反应（docs/046）。聚合一律 1 单体 → 1 链节；条件是温度窗口加催化剂，
 * 压力由设备把关（机器 = 条件提供者，ADR-003）。原子守恒由 PolymerRulesTest 断言。
 */
public final class PolymerReactions {
    private static final List<Reaction> ALL = new ArrayList<>();
    private static final double MAX = Double.MAX_VALUE;

    private static Reaction add(Reaction reaction) {
        ALL.add(reaction);
        return reaction;
    }

    private static Reaction.Condition window(double minK, double maxK) {
        return new Reaction.Condition(minK, maxK, null);
    }

    private static Reaction.Condition over(double minK, double maxK, Substance catalyst) {
        return new Reaction.Condition(minK, maxK, catalyst);
    }

    // —— 天然橡胶：胶乳见酸即凝（种植园用稀硫酸或甲酸；酸是凝聚剂，不进产物）。
    public static final Reaction LATEX_COAGULATION = add(Reaction.of("latex_coagulation")
            .reactant(LATEX_RUBBER, 1).product(NATURAL_RUBBER, 1)
            .condition(over(273, 373, FluidSubstances.SULFURIC_ACID)).build());

    // —— 丁钠橡胶（Buna，1929）：丁二烯在金属钠上聚合，约 330 K。
    public static final Reaction BUNA_POLYMERISATION = add(Reaction.of("buna_polymerisation")
            .reactant(PetroleumSubstances.BUTADIENE, 1).product(POLYBUTADIENE, 1)
            .condition(over(300, 380, ElectricSubstances.SODIUM)).build());

    // —— 丁苯橡胶（GR-S，1942 年起顶替天然胶）。三步：苯和乙烯在氯化铝上烷基化成乙苯（Friedel–Crafts，
    // 1930 年代的工业路线，液相 360～400 K，这里按管式炉的气相窗口放宽到 500）；乙苯高温脱氢出苯乙烯
    //（真实主流是铁系触媒加水汽，模组已有的铬绿正是 Houdry 法脱氢用的铬系，取它）；
    // 丁二烯和苯乙烯按 6:1（质量 76:24，胎面胶的通配方）在带水的釜里乳液共聚，痕量氧顶替过硫酸盐引发剂。
    public static final Reaction ALUMINUM_CHLORIDE_SYNTHESIS = add(Reaction.of("aluminum_chloride_synthesis")
            .reactant(SynthesisSubstances.ALUMINUM, 2).reactant(FluidSubstances.CHLORINE, 3)
            .product(ALUMINUM_CHLORIDE, 2).condition(window(500, 1100)).build());
    public static final Reaction ETHYLBENZENE_SYNTHESIS = add(Reaction.of("ethylbenzene_synthesis")
            .reactant(OrganicSubstances.BENZENE, 1).reactant(PetroleumSubstances.ETHYLENE, 1)
            .product(PetroleumSubstances.ETHYLBENZENE, 1)
            .condition(over(360, 500, ALUMINUM_CHLORIDE)).build());
    public static final Reaction STYRENE_DEHYDROGENATION = add(Reaction.of("styrene_dehydrogenation")
            .reactant(PetroleumSubstances.ETHYLBENZENE, 1)
            .product(STYRENE, 1).product(TRTRSubstances.HYDROGEN, 1)
            .condition(over(850, 950, SynthesisSubstances.CHROMIA)).build());
    public static final Reaction SBR_COPOLYMERISATION = add(Reaction.of("sbr_copolymerisation")
            .reactant(PetroleumSubstances.BUTADIENE, 6).reactant(STYRENE, 1).product(SBR, 1)
            .condition(over(300, 378, TRTRSubstances.OXYGEN)).build());

    // —— 高压聚乙烯（ICI）：440～560 K、≥ 1200 atm（压力由聚合釜把关），痕量氧做引发剂。
    public static final Reaction ETHYLENE_POLYMERISATION = add(Reaction.of("ethylene_polymerisation")
            .reactant(PetroleumSubstances.ETHYLENE, 1).product(POLYETHYLENE, 1)
            .condition(over(410, 560, TRTRSubstances.OXYGEN)).build());
    // —— 低压聚乙烯（Phillips 1951）：铬氧化物催化，30～40 atm、340～450 K（压力和"见氧中毒"由聚合釜把关）。
    // 真实载体是硅胶上的 CrO3，模组记到铬绿一种；淤浆的轻烃溶剂用釜里的水相顶替，注明在 docs/046。
    public static final Reaction PHILLIPS_POLYMERISATION = add(Reaction.of("phillips_polymerisation")
            .reactant(PetroleumSubstances.ETHYLENE, 1).product(HDPE, 1)
            .condition(over(340, 450, SynthesisSubstances.CHROMIA)).build());

    /** 氧多了，聚合一起步就飞温分解：乙烯炸成炭黑和甲烷，ICI 的高压釜炸过不止一次。窗口同聚合。 */
    public static final Reaction ETHYLENE_RUNAWAY = add(Reaction.of("ethylene_runaway")
            .reactant(PetroleumSubstances.ETHYLENE, 1)
            .product(TRTRSubstances.CARBON, 1).product(PetroleumSubstances.METHANE, 1)
            .condition(window(410, MAX)).build());

    // —— 电石法氯乙烯（1912 起的工业路线）：乙炔加氯化氢，升汞触媒，380～480 K。
    public static final Reaction MERCURIC_CHLORIDE_SYNTHESIS = add(Reaction.of("mercuric_chloride_synthesis")
            .reactant(LeadSilverSubstances.MERCURY, 1).reactant(FluidSubstances.CHLORINE, 1)
            .product(MERCURIC_CHLORIDE, 1).condition(window(500, 800)).build());
    public static final Reaction VINYL_CHLORIDE_SYNTHESIS = add(Reaction.of("vinyl_chloride_synthesis")
            .reactant(ACETYLENE, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 1)
            .product(VINYL_CHLORIDE, 1).condition(over(380, 480, MERCURIC_CHLORIDE)).build());
    // 氯乙烯在带水的釜里悬浮聚合，温和温度，痕量氧当引发剂（真实用过氧化物；氧是它的替身）。
    public static final Reaction VINYL_POLYMERISATION = add(Reaction.of("vinyl_polymerisation")
            .reactant(VINYL_CHLORIDE, 1).product(PVC, 1)
            .condition(over(310, 378, TRTRSubstances.OXYGEN)).build());
    /** PVC 过热（≥ 480 K）或着火就放氯化氢，剩下炭：这是它不能进锅炉的理由。 */
    public static final Reaction PVC_DECOMPOSITION = add(Reaction.of("pvc_decomposition")
            .reactant(PVC, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 1)
            .product(TRTRSubstances.CARBON, 2).product(TRTRSubstances.HYDROGEN, 1)
            .condition(window(480, MAX)).build());

    // —— 聚四氟乙烯的三步（1938）：甲烷氯化到氯仿，气相氟化换出 R-22，高温裂解成四氟乙烯。
    public static final Reaction METHANE_CHLORINATION = add(Reaction.of("methane_chlorination")
            .reactant(PetroleumSubstances.METHANE, 1).reactant(FluidSubstances.CHLORINE, 3)
            .product(CHLOROFORM, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 3)
            .condition(window(570, 800)).build());
    // 真实工艺是锑盐液相或铬系气相；铬绿（Cr2O3）模组里已有，取气相路线。
    public static final Reaction CHLOROFORM_FLUORINATION = add(Reaction.of("chloroform_fluorination")
            .reactant(CHLOROFORM, 1).reactant(SynthesisSubstances.HYDROFLUORIC_ACID, 2)
            .product(CHLORODIFLUOROMETHANE, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 2)
            .condition(over(550, 700, SynthesisSubstances.CHROMIA)).build());
    public static final Reaction R22_PYROLYSIS = add(Reaction.of("r22_pyrolysis")
            .reactant(CHLORODIFLUOROMETHANE, 2)
            .product(TETRAFLUOROETHYLENE, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 2)
            .condition(window(920, 1200)).build());
    // 四氟乙烯其实自己就会聚（Plunkett 的钢瓶）；釜里仍按痕量氧引发记，和别的聚合一个写法。
    public static final Reaction TFE_POLYMERISATION = add(Reaction.of("tfe_polymerisation")
            .reactant(TETRAFLUOROETHYLENE, 1).product(PTFE, 1)
            .condition(over(280, 378, TRTRSubstances.OXYGEN)).build());

    // —— 尼龙 66（卡罗瑟斯 1935）。杜邦最初的工业路线从苯酚起：苯酚加氢成环己醇（气相过镍，1930 年代即有），
    // 硝酸氧化成己二酸（至今的实法，副产一氧化二氮——己二酸厂是 N2O 最大的工业来源），
    // 己二酸加氨脱水、再加氢成己二胺。脱水（磷酸盐上成己二腈）和加氢（镍上）两步都是"料舟装催化剂、
    // 通气、看温度窗"，玩家在本章已做过两回，按模组的并步规矩并成一步记总账，写在 docs/046。
    public static final Reaction PHENOL_HYDROGENATION = add(Reaction.of("phenol_hydrogenation")
            .reactant(OrganicSubstances.PHENOL, 1).reactant(TRTRSubstances.HYDROGEN, 3)
            .product(CYCLOHEXANOL, 1)
            .condition(over(400, 480, SynthesisSubstances.NICKEL)).build());
    /** 硝酸氧化（60～80 ℃，工业自 1940 年代）：2 mol 硝酸对 1 mol 环己醇，副产笑气放空。 */
    public static final Reaction ADIPIC_OXIDATION = add(Reaction.of("adipic_oxidation")
            .reactant(CYCLOHEXANOL, 1).reactant(FluidSubstances.NITRIC_ACID, 2)
            .product(ADIPIC_ACID, 1).product(NITROUS_OXIDE, 1).product(TRTRSubstances.WATER, 2)
            .condition(window(330, 373)).build());
    /** 并步的总账：己二酸（舟里的熔液）通氨和氢过镍。真实分两步（570～620 K 成己二腈，再 400 K 镍上加氢）。 */
    public static final Reaction HMDA_SYNTHESIS = add(Reaction.of("hmda_synthesis")
            .reactant(ADIPIC_ACID, 1).reactant(FluidSubstances.AMMONIA, 2).reactant(TRTRSubstances.HYDROGEN, 4)
            .product(HEXAMETHYLENEDIAMINE, 1).product(TRTRSubstances.WATER, 4)
            .condition(over(570, 610, SynthesisSubstances.NICKEL)).build());
    /** 熔融缩聚（杜邦的高压釜，543～558 K）：等摩尔的酸和胺，脱两份水。干釜的夹套（540 K）正好压在窗口里。 */
    public static final Reaction NYLON_POLYCONDENSATION = add(Reaction.of("nylon_polycondensation")
            .reactant(ADIPIC_ACID, 1).reactant(HEXAMETHYLENEDIAMINE, 1)
            .product(NYLON66, 1).product(TRTRSubstances.WATER, 2)
            .condition(window(500, 560)).build());

    // —— 芳纶（PPTA，1965）。对苯二甲酸走杜邦 Amoco 之前的稀硝酸氧化路线（1949 起），和己二酸同一口缸、
    // 同一种氧化剂；酰氯走苯三氯甲基化的归中法（侧链氯化到六氯对二甲苯，再与对苯二甲酸归中，
    // 两步同炉同舟，按并步规矩记一条总账）；二胺照苯胺紫的老办法——热混酸再硝化一步、铁屑还原。
    public static final Reaction TPA_OXIDATION = add(Reaction.of("tpa_oxidation")
            .reactant(XYLENE, 2).reactant(FluidSubstances.NITRIC_ACID, 6)
            .product(TEREPHTHALIC_ACID, 2).product(NITROUS_OXIDE, 3).product(TRTRSubstances.WATER, 7)
            .condition(window(340, 373)).build());
    /** 侧链氯化 + 归中（370～410 K，二甲苯沸点之下免得蒸走）：一份二甲苯配一份对苯二甲酸，氯化氢从管口出去。 */
    public static final Reaction TPC_CHLORINATION = add(Reaction.of("tpc_chlorination")
            .reactant(XYLENE, 1).reactant(TEREPHTHALIC_ACID, 1).reactant(FluidSubstances.CHLORINE, 6)
            .product(TEREPHTHALOYL_CHLORIDE, 2).product(FluidSubstances.HYDROCHLORIC_ACID, 8)
            .condition(window(370, 410)).build());
    /** 热混酸再硝化一步（333 K 之上——苯胺紫那一章特意不让它热过的正是这一步）。 */
    public static final Reaction DINITRATION = add(Reaction.of("benzene_dinitration")
            .reactant(OrganicSubstances.NITROBENZENE, 1).reactant(FluidSubstances.NITRIC_ACID, 1)
            .product(DINITROBENZENE, 1).product(TRTRSubstances.WATER, 1)
            .condition(over(333, 373, FluidSubstances.SULFURIC_ACID)).build());
    /** 贝尚还原的翻版：两个硝基要 12 个电子，铁屑给足。 */
    public static final Reaction PPD_REDUCTION = add(Reaction.of("ppd_reduction")
            .reactant(DINITROBENZENE, 2).reactant(TRTRSubstances.IRON, 9).reactant(TRTRSubstances.WATER, 4)
            .product(PHENYLENEDIAMINE, 2).product(TRTRSubstances.MAGNETITE, 3)
            .condition(over(340, 373, FluidSubstances.HYDROCHLORIC_ACID)).build());
    /** 低温缩聚（杜邦 1965 的实法在酰胺溶剂里、5～25 ℃）：缸里的水顶替溶剂（注明），冷是真的闸——
     * 热了酰氯先被水解掉。氯化氢留在缸里成盐酸。 */
    public static final Reaction ARAMID_POLYCONDENSATION = add(Reaction.of("aramid_polycondensation")
            .reactant(TEREPHTHALOYL_CHLORIDE, 1).reactant(PHENYLENEDIAMINE, 1)
            .product(PPTA, 1).product(FluidSubstances.HYDROCHLORIC_ACID, 2)
            .condition(window(273, 310)).build());

    // —— 槽法炭黑：天然气的小火舔着铁槽，缺氧的火心把碳析在槽底上。配平按火心一份计。
    public static final Reaction CHANNEL_BLACK = add(Reaction.of("channel_black")
            .reactant(PetroleumSubstances.METHANE, 1).reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.CARBON, 1).product(TRTRSubstances.WATER, 2)
            .condition(window(1100, 2000)).build());

    public static List<Reaction> all() {
        return List.copyOf(ALL);
    }

    public static void bootstrap() {}

    private PolymerReactions() {}
}
