package com.trtr.chem;

import static com.trtr.chem.ChemWorksSubstances.*;
import static com.trtr.chem.FluidSubstances.*;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 无机化工模块（M4b）的反应（docs/016「酸」「碱、氯、氮、磷」两张表）。
 * 条件为"溶液"或温度窗口落在液态水范围内的几条，由 {@link #appendAqueous()} 追加进容器默认的
 * {@link FluidReactions#AQUEOUS}；干法的几条由各设备自己的注册表取用。
 */
public final class ChemWorksReactions {
    private static Reaction.Condition between(double minK, double maxK) {
        return new Reaction.Condition(minK, maxK, null);
    }

    private static Reaction.Condition above(double minK) {
        return new Reaction.Condition(minK, Double.MAX_VALUE, null);
    }

    private static Reaction.Condition below(double maxK) {
        return new Reaction.Condition(0, maxK, null);
    }

    // —— 硫酸 ——
    /** S + O2 → SO2（硫磺炉）。 */
    public static final Reaction SULFUR_COMBUSTION = Reaction.of("sulfur_combustion")
            .reactant(LeadSilverSubstances.SULFUR, 1).reactant(TRTRSubstances.OXYGEN, 1)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 1).condition(above(520)).build();
    /** SO2 + NO2 + H2O → H2SO4 + NO（铅室）。 */
    public static final Reaction CHAMBER_OXIDATION = Reaction.of("chamber_oxidation")
            .reactant(TRTRSubstances.SULFUR_DIOXIDE, 1).reactant(NITROGEN_DIOXIDE, 1).reactant(TRTRSubstances.WATER, 1)
            .product(SULFURIC_ACID, 1).product(NITRIC_OXIDE, 1).condition(below(400)).build();
    /** 2NO + O2 → 2NO2（铅室、硝酸塔）。 */
    public static final Reaction NITRIC_OXIDE_OXIDATION = Reaction.of("nitric_oxide_oxidation")
            .reactant(NITRIC_OXIDE, 2).reactant(TRTRSubstances.OXYGEN, 1)
            .product(NITROGEN_DIOXIDE, 2).condition(below(420)).build();
    /** 2SO2 + O2 → 2SO3（转化器，700～900 K；催化剂活性由设备按铂、钒与中毒程度折算）。 */
    public static final Reaction CONTACT_OXIDATION = Reaction.of("contact_oxidation")
            .reactant(TRTRSubstances.SULFUR_DIOXIDE, 2).reactant(TRTRSubstances.OXYGEN, 1)
            .product(FluidSubstances.SULFUR_TRIOXIDE, 2).condition(between(700, 900)).build();

    // —— 盐酸与芒硝 ——
    /**
     * NaCl + H2SO4 → NaHSO4 + HCl（铸铁锅，380～800 K）。
     * 下限在水的沸点之上：稀酸的盐水煮不出盐酸，要把水熬干、让浓酸直接浇在盐上才反应。
     */
    public static final Reaction SALT_CAKE_FIRST = Reaction.of("salt_cake_first")
            .reactant(SODIUM_CHLORIDE, 1).reactant(SULFURIC_ACID, 1)
            .product(SODIUM_BISULFATE, 1).product(HYDROCHLORIC_ACID, 1).condition(between(380, 800)).build();
    /** NaCl + NaHSO4 → Na2SO4 + HCl（反射炉，≥800 K；在陶窑里烧蒸干的盐饼料）。 */
    public static final Reaction SALT_CAKE_SECOND = Reaction.of("salt_cake_second")
            .reactant(SODIUM_CHLORIDE, 1).reactant(SODIUM_BISULFATE, 1)
            .product(SODIUM_SULFATE, 1).product(HYDROCHLORIC_ACID, 1).condition(above(800)).build();

    // —— 硝酸 ——
    /** KNO3 + H2SO4 → KHSO4 + HNO3（甑，≥400 K：水烧干后甑温才能过 400）。 */
    public static final Reaction NITRIC_FROM_NITRE = Reaction.of("nitric_from_nitre")
            .reactant(POTASSIUM_NITRATE, 1).reactant(SULFURIC_ACID, 1)
            .product(POTASSIUM_BISULFATE, 1).product(NITRIC_ACID, 1).condition(above(400)).build();

    // —— 纯碱：路布兰 ——
    /** Na2SO4 + 2C → Na2S + 2CO2（黑灰炉，≥1150 K）。 */
    public static final Reaction LEBLANC_REDUCTION = Reaction.of("leblanc_reduction")
            .reactant(SODIUM_SULFATE, 1).reactant(TRTRSubstances.CARBON, 2)
            .product(SODIUM_SULFIDE, 1).product(TRTRSubstances.CARBON_DIOXIDE, 2).condition(above(1150)).build();
    /** Na2S + CaCO3 → Na2CO3 + CaS（黑灰炉，≥1150 K）。 */
    public static final Reaction LEBLANC_EXCHANGE = Reaction.of("leblanc_exchange")
            .reactant(SODIUM_SULFIDE, 1).reactant(TRTRSubstances.CALCIUM_CARBONATE, 1)
            .product(SODIUM_CARBONATE, 1).product(CALCIUM_SULFIDE, 1).condition(above(1150)).build();

    // —— 纯碱：索尔维 ——
    /** NaCl + NH3 + CO2 + H2O → NaHCO3 + NH4Cl（碳化塔，<310 K）。 */
    public static final Reaction SOLVAY_CARBONATION = Reaction.of("solvay_carbonation")
            .reactant(SODIUM_CHLORIDE, 1).reactant(AMMONIA, 1).reactant(TRTRSubstances.CARBON_DIOXIDE, 1)
            .reactant(TRTRSubstances.WATER, 1)
            .product(SODIUM_BICARBONATE, 1).product(AMMONIUM_CHLORIDE, 1).condition(below(310)).build();
    /** 2NaHCO3 → Na2CO3 + H2O + CO2（煅烧，≥420 K）。 */
    public static final Reaction BICARBONATE_CALCINATION = Reaction.of("bicarbonate_calcination")
            .reactant(SODIUM_BICARBONATE, 2)
            .product(SODIUM_CARBONATE, 1).product(TRTRSubstances.WATER, 1).product(TRTRSubstances.CARBON_DIOXIDE, 1)
            .condition(above(420)).build();
    /** 2NH4Cl + Ca(OH)2 → CaCl2 + 2NH3 + 2H2O（蒸氨，≥350 K）。 */
    public static final Reaction AMMONIA_RECOVERY = Reaction.of("ammonia_recovery")
            .reactant(AMMONIUM_CHLORIDE, 2).reactant(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .product(CALCIUM_CHLORIDE, 1).product(AMMONIA, 2).product(TRTRSubstances.WATER, 2)
            .condition(above(350)).build();

    // —— 氯与漂白 ——
    /** MnO2 + 4HCl → MnCl2 + Cl2 + 2H2O（韦尔登法，≥330 K）。 */
    public static final Reaction WELDON_CHLORINE = Reaction.of("weldon_chlorine")
            .reactant(PYROLUSITE, 1).reactant(HYDROCHLORIC_ACID, 4)
            .product(MANGANESE_CHLORIDE, 1).product(CHLORINE, 1).product(TRTRSubstances.WATER, 2)
            .condition(above(330)).build();
    /** 2Ca(OH)2 + 2Cl2 → Ca(ClO)2 + CaCl2 + 2H2O（漂白粉室，<320 K）。 */
    public static final Reaction BLEACHING_POWDER = Reaction.of("bleaching_powder")
            .reactant(TRTRSubstances.CALCIUM_HYDROXIDE, 2).reactant(CHLORINE, 2)
            .product(CALCIUM_HYPOCHLORITE, 1).product(CALCIUM_CHLORIDE, 1).product(TRTRSubstances.WATER, 2)
            .condition(below(320)).build();

    // —— 化肥与火药 ——
    /** NH3 + HCl → NH4Cl（白烟检漏；溶液里直接成盐）。 */
    public static final Reaction AMMONIUM_CHLORIDE_FORMATION = Reaction.of("ammonium_chloride_formation")
            .reactant(AMMONIA, 1).reactant(HYDROCHLORIC_ACID, 1)
            .product(AMMONIUM_CHLORIDE, 1).condition(below(500)).build();
    /** 2NH3 + H2SO4 → (NH4)2SO4（饱和器）。 */
    public static final Reaction AMMONIUM_SULFATE_FORMATION = Reaction.of("ammonium_sulfate_formation")
            .reactant(AMMONIA, 2).reactant(SULFURIC_ACID, 1)
            .product(AMMONIUM_SULFATE, 1).condition(between(273, 373)).build();
    /** Ca3(PO4)2 + 2H2SO4 → Ca(H2PO4)2 + 2CaSO4（混合槽，常温）。 */
    public static final Reaction SUPERPHOSPHATE = Reaction.of("superphosphate")
            .reactant(LeadSilverSubstances.TRICALCIUM_PHOSPHATE, 1).reactant(SULFURIC_ACID, 2)
            .product(MONOCALCIUM_PHOSPHATE, 1).product(ANHYDRITE, 2).condition(between(273, 373)).build();
    /** 2KNO3 + 3C + S → K2S + N2 + 3CO2（引燃；爆破由破岩模块结算，这里只进目录）。 */
    public static final Reaction BLACK_POWDER = Reaction.of("black_powder")
            .reactant(POTASSIUM_NITRATE, 2).reactant(TRTRSubstances.CARBON, 3).reactant(LeadSilverSubstances.SULFUR, 1)
            .product(POTASSIUM_SULFIDE, 1).product(NITROGEN, 1).product(TRTRSubstances.CARBON_DIOXIDE, 3)
            .condition(above(450)).build();

    // —— 提钒：钒渣 → 五氧化二钒 ——
    /** 4FeV2O4 + 4Na2CO3 + 5O2 → 8NaVO3 + 2Fe2O3 + 4CO2（钠化焙烧，陶窑，≥1000 K）。 */
    public static final Reaction VANADIUM_ROASTING = Reaction.of("vanadium_roasting")
            .reactant(IronworksChemistry.COULSONITE, 4).reactant(SODIUM_CARBONATE, 4).reactant(TRTRSubstances.OXYGEN, 5)
            .product(SODIUM_METAVANADATE, 8).product(TRTRSubstances.HEMATITE, 2).product(TRTRSubstances.CARBON_DIOXIDE, 4)
            .condition(above(1000)).build();
    /** NaVO3 + NH4Cl → NH4VO3↓ + NaCl（浸出液加氯化铵沉钒）。 */
    public static final Reaction VANADATE_PRECIPITATION = Reaction.of("vanadate_precipitation")
            .reactant(SODIUM_METAVANADATE, 1).reactant(AMMONIUM_CHLORIDE, 1)
            .product(AMMONIUM_METAVANADATE, 1).product(SODIUM_CHLORIDE, 1).condition(between(273, 373)).build();
    /** 2NaVO3 + (NH4)2SO4 → 2NH4VO3↓ + Na2SO4（用硫酸铵沉钒）。 */
    public static final Reaction VANADATE_PRECIPITATION_SULFATE = Reaction.of("vanadate_precipitation_sulfate")
            .reactant(SODIUM_METAVANADATE, 2).reactant(AMMONIUM_SULFATE, 1)
            .product(AMMONIUM_METAVANADATE, 2).product(SODIUM_SULFATE, 1).condition(between(273, 373)).build();
    /** 2NH4VO3 → V2O5 + 2NH3 + H2O（煅烧，≥650 K）。 */
    public static final Reaction METAVANADATE_CALCINATION = Reaction.of("metavanadate_calcination")
            .reactant(AMMONIUM_METAVANADATE, 2)
            .product(VANADIUM_PENTOXIDE, 1).product(AMMONIA, 2).product(TRTRSubstances.WATER, 1).condition(above(650)).build();

    /** 追加进容器默认反应表的几条：温度窗口与液态水有交集，在锅、缸、甑里自然发生。 */
    private static final List<Reaction> AQUEOUS_ADDITIONS = List.of(
            SALT_CAKE_FIRST, NITRIC_FROM_NITRE, AMMONIA_RECOVERY, WELDON_CHLORINE,
            AMMONIUM_CHLORIDE_FORMATION, AMMONIUM_SULFATE_FORMATION, SUPERPHOSPHATE,
            VANADATE_PRECIPITATION, VANADATE_PRECIPITATION_SULFATE);

    private static final AtomicBoolean APPENDED = new AtomicBoolean();

    /** 把溶液反应追加进 {@link FluidReactions#AQUEOUS}（幂等）。模块 init 与规则测试都可调用。 */
    public static void appendAqueous() {
        if (APPENDED.compareAndSet(false, true)) {
            AQUEOUS_ADDITIONS.forEach(FluidReactions::append);
        }
    }

    public static List<Reaction> all() {
        return List.of(SULFUR_COMBUSTION, CHAMBER_OXIDATION, NITRIC_OXIDE_OXIDATION, CONTACT_OXIDATION,
                SALT_CAKE_FIRST, SALT_CAKE_SECOND, NITRIC_FROM_NITRE, LEBLANC_REDUCTION, LEBLANC_EXCHANGE,
                SOLVAY_CARBONATION, BICARBONATE_CALCINATION, AMMONIA_RECOVERY, WELDON_CHLORINE, BLEACHING_POWDER,
                AMMONIUM_CHLORIDE_FORMATION, AMMONIUM_SULFATE_FORMATION, SUPERPHOSPHATE, BLACK_POWDER,
                VANADIUM_ROASTING, VANADATE_PRECIPITATION, VANADATE_PRECIPITATION_SULFATE, METAVANADATE_CALCINATION);
    }

    private ChemWorksReactions() {}
}
