package com.trtr.semiconductor;

import static com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID;
import static com.trtr.chem.FluidSubstances.NITRIC_ACID;
import static com.trtr.chem.FluidSubstances.SODIUM_SULFATE;
import static com.trtr.chem.FluidSubstances.SULFURIC_ACID;
import static com.trtr.chem.SynthesisSubstances.HYDROFLUORIC_ACID;
import static com.trtr.chem.SynthesisSubstances.NITRIC_OXIDE;
import static com.trtr.chem.TRTRSubstances.HYDROGEN;
import static com.trtr.chem.TRTRSubstances.OXYGEN;
import static com.trtr.chem.TRTRSubstances.SILICA;
import static com.trtr.chem.TRTRSubstances.SULFUR_DIOXIDE;
import static com.trtr.chem.TRTRSubstances.WATER;
import static com.trtr.semiconductor.SemiconductorSubstances.*;

import java.util.List;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Reaction;
import com.trtr.process.Roasting;

/** 半导体的反应。理由见 docs/044-semiconductors.md。 */
public final class SemiconductorReactions {
    private static final double MAX = Double.MAX_VALUE;

    private static Reaction.Condition window(double min, double max) {
        return new Reaction.Condition(min, max, null);
    }

    // —— 锌厂的下脚：焙烧闪锌矿时锗、铟、镓一起变成氧化物，不挥发也不溶于稀硫酸，留在渣里 ——
    public static final Reaction GERMANIUM_ROASTING = Reaction.of("germanium_roasting").condition(window(1000, MAX))
            .reactant(GERMANIUM_SULFIDE, 1).reactant(OXYGEN, 3).product(GERMANIUM_DIOXIDE, 1).product(SULFUR_DIOXIDE, 2).build();
    public static final Reaction INDIUM_ROASTING = Reaction.of("indium_roasting").condition(window(1000, MAX))
            .reactant(INDIUM_SULFIDE, 2).reactant(OXYGEN, 9).product(INDIUM_OXIDE, 2).product(SULFUR_DIOXIDE, 6).build();
    public static final Reaction GALLIUM_ROASTING = Reaction.of("gallium_roasting").condition(window(1000, MAX))
            .reactant(GALLIUM_SULFIDE, 2).reactant(OXYGEN, 9).product(GALLIUM_OXIDE, 2).product(SULFUR_DIOXIDE, 6).build();

    // —— 氯化：浓盐酸里热着才成四氯化锗；冷了、稀了就倒回去水解。325 K 以上氯化，320 K 以下水解 ——
    public static final double CHLORINATION_K = 325;
    public static final double HYDROLYSIS_K = 320;
    public static final Reaction GERMANIUM_CHLORINATION = Reaction.of("germanium_chlorination").condition(window(CHLORINATION_K, MAX))
            .reactant(GERMANIUM_DIOXIDE, 1).reactant(HYDROCHLORIC_ACID, 4).product(GERMANIUM_TETRACHLORIDE, 1).product(WATER, 2).build();
    public static final Reaction ARSENIC_CHLORINATION = Reaction.of("arsenic_chlorination").condition(window(CHLORINATION_K, MAX))
            .reactant(Roasting.ARSENIC_TRIOXIDE, 1).reactant(HYDROCHLORIC_ACID, 6).product(ARSENIC_TRICHLORIDE, 2).product(WATER, 3).build();
    public static final Reaction GERMANIUM_HYDROLYSIS = Reaction.of("germanium_hydrolysis").condition(window(0, HYDROLYSIS_K))
            .reactant(GERMANIUM_TETRACHLORIDE, 1).reactant(WATER, 2).product(GERMANIUM_DIOXIDE, 1).product(HYDROCHLORIC_ACID, 4).build();
    public static final Reaction ARSENIC_HYDROLYSIS = Reaction.of("arsenic_hydrolysis").condition(window(0, HYDROLYSIS_K))
            .reactant(ARSENIC_TRICHLORIDE, 2).reactant(WATER, 3).product(Roasting.ARSENIC_TRIOXIDE, 1).product(HYDROCHLORIC_ACID, 6).build();
    public static final Reaction INDIUM_LEACHING = Reaction.of("indium_leaching").condition(window(273, MAX))
            .reactant(INDIUM_OXIDE, 1).reactant(HYDROCHLORIC_ACID, 6).product(INDIUM_CHLORIDE, 2).product(WATER, 3).build();
    public static final Reaction GALLIUM_LEACHING = Reaction.of("gallium_leaching").condition(window(273, MAX))
            .reactant(GALLIUM_OXIDE, 1).reactant(HYDROCHLORIC_ACID, 6).product(GALLIUM_CHLORIDE, 2).product(WATER, 3).build();
    /** 烟尘里多半是氧化锌，也吃盐酸：先用稀硫酸把它洗掉才省酸。 */
    public static final Reaction ZINC_OXIDE_CHLORINATION = Reaction.of("zinc_oxide_chlorination").condition(window(273, MAX))
            .reactant(com.trtr.chem.LeadSilverSubstances.ZINC_OXIDE, 1).reactant(HYDROCHLORIC_ACID, 2).product(ZINC_CHLORIDE, 1).product(WATER, 1).build();
    /** 置换：锌把铟、铝把镓从溶液里换出来，成海绵状沉底。 */
    public static final Reaction INDIUM_CEMENTATION = Reaction.of("indium_cementation").condition(window(273, MAX))
            .reactant(INDIUM_CHLORIDE, 2).reactant(ElectricSubstances.ZINC, 3).product(INDIUM, 2).product(ZINC_CHLORIDE, 3).build();
    public static final Reaction GALLIUM_CEMENTATION = Reaction.of("gallium_cementation").condition(window(273, MAX))
            .reactant(GALLIUM_CHLORIDE, 1).reactant(ElectricSubstances.ALUMINUM, 1).product(GALLIUM, 1).product(ALUMINUM_CHLORIDE, 1).build();
    public static final Reaction BORIC_ACID_FORMATION = Reaction.of("boric_acid_formation").condition(window(273, MAX))
            .reactant(LimeChemistry.BORAX, 1).reactant(SULFURIC_ACID, 1)
            .product(BORIC_ACID, 4).product(SODIUM_SULFATE, 1).product(WATER, 5).build();

    /** 氯硅烷见水：冒白烟，出一团硅胶和盐酸。 */
    public static final Reaction TRICHLOROSILANE_HYDROLYSIS = Reaction.of("trichlorosilane_hydrolysis").condition(window(0, MAX))
            .reactant(TRICHLOROSILANE, 1).reactant(WATER, 2).product(SILICA, 1).product(HYDROCHLORIC_ACID, 3).product(HYDROGEN, 1).build();
    public static final Reaction TETRACHLORIDE_HYDROLYSIS = Reaction.of("tetrachloride_hydrolysis").condition(window(0, MAX))
            .reactant(SILICON_TETRACHLORIDE, 1).reactant(WATER, 2).product(SILICA, 1).product(HYDROCHLORIC_ACID, 4).build();

    /** 二氧化锗用氢还原；热过了头先成一氧化锗，升华跑掉。 */
    public static final Reaction GERMANIUM_REDUCTION = Reaction.of("germanium_reduction").condition(window(Lab.REDUCTION_K, MAX))
            .reactant(GERMANIUM_DIOXIDE, 1).reactant(HYDROGEN, 2).product(GERMANIUM, 1).product(WATER, 2).build();

    // —— 硅：氯化、还原。流化床和热棒上的份额见 Chlorosilanes ——
    public static final Reaction TRICHLOROSILANE_SYNTHESIS = Reaction.of("trichlorosilane_synthesis").condition(window(Chlorosilanes.BED_MIN_K, MAX))
            .reactant(SILICON, 1).reactant(HYDROCHLORIC_ACID, 3).product(TRICHLOROSILANE, 1).product(HYDROGEN, 1).build();
    public static final Reaction TETRACHLORIDE_SYNTHESIS = Reaction.of("tetrachloride_synthesis").condition(window(Chlorosilanes.BED_MIN_K, MAX))
            .reactant(SILICON, 1).reactant(HYDROCHLORIC_ACID, 4).product(SILICON_TETRACHLORIDE, 1).product(HYDROGEN, 2).build();
    public static final Reaction TETRACHLORIDE_HYDROGENATION = Reaction.of("tetrachloride_hydrogenation")
            .condition(window(Chlorosilanes.HYDROGENATION_K, MAX))
            .reactant(SILICON_TETRACHLORIDE, 3).reactant(SILICON, 1).reactant(HYDROGEN, 2).product(TRICHLOROSILANE, 4).build();
    public static final Reaction SIEMENS_DEPOSITION = Reaction.of("siemens_deposition").condition(window(Chlorosilanes.ROD_MIN_K, MAX))
            .reactant(TRICHLOROSILANE, 1).reactant(HYDROGEN, 1).product(SILICON, 1).product(HYDROCHLORIC_ACID, 3).build();
    public static final Reaction SIEMENS_SIDE = Reaction.of("siemens_side").condition(window(Chlorosilanes.ROD_MIN_K, MAX))
            .reactant(TRICHLOROSILANE, 4).product(SILICON, 1).product(SILICON_TETRACHLORIDE, 3).product(HYDROGEN, 2).build();

    // —— 腐蚀：硝酸把表面氧化，氢氟酸把氧化物带走 ——
    public static final Reaction SILICON_ETCHING = Reaction.of("silicon_etching")
            .reactant(SILICON, 3).reactant(NITRIC_ACID, 4).reactant(HYDROFLUORIC_ACID, 18)
            .product(FLUOROSILICIC_ACID, 3).product(NITRIC_OXIDE, 4).product(WATER, 8).build();
    public static final Reaction GERMANIUM_ETCHING = Reaction.of("germanium_etching")
            .reactant(GERMANIUM, 3).reactant(NITRIC_ACID, 4).reactant(HYDROFLUORIC_ACID, 18)
            .product(FLUOROGERMANIC_ACID, 3).product(NITRIC_OXIDE, 4).product(WATER, 8).build();
    public static final Reaction SILICA_ETCHING = Reaction.of("silica_etching")
            .reactant(SILICA, 1).reactant(HYDROFLUORIC_ACID, 6).product(FLUOROSILICIC_ACID, 1).product(WATER, 2).build();

    /** 容器里自己会发生的，登记进水溶液反应表。硅、锗的腐蚀和硅胶遇氢氟酸也在里面：废料投进酸里一样溶。 */
    static final List<Reaction> AQUEOUS = List.of(ZINC_OXIDE_CHLORINATION, GERMANIUM_CHLORINATION, ARSENIC_CHLORINATION, GERMANIUM_HYDROLYSIS, ARSENIC_HYDROLYSIS,
            INDIUM_LEACHING, GALLIUM_LEACHING, INDIUM_CEMENTATION, GALLIUM_CEMENTATION, BORIC_ACID_FORMATION,
            TRICHLOROSILANE_HYDROLYSIS, TETRACHLORIDE_HYDROLYSIS, SILICON_ETCHING, GERMANIUM_ETCHING, SILICA_ETCHING);

    public static List<Reaction> all() {
        return List.of(GERMANIUM_ROASTING, INDIUM_ROASTING, GALLIUM_ROASTING, GERMANIUM_CHLORINATION, ARSENIC_CHLORINATION,
                GERMANIUM_HYDROLYSIS, ARSENIC_HYDROLYSIS, INDIUM_LEACHING, GALLIUM_LEACHING, INDIUM_CEMENTATION, GALLIUM_CEMENTATION,
                BORIC_ACID_FORMATION, TRICHLOROSILANE_HYDROLYSIS, TETRACHLORIDE_HYDROLYSIS, GERMANIUM_REDUCTION, TRICHLOROSILANE_SYNTHESIS,
                TETRACHLORIDE_SYNTHESIS, TETRACHLORIDE_HYDROGENATION, SIEMENS_DEPOSITION, SIEMENS_SIDE, SILICON_ETCHING, GERMANIUM_ETCHING,
                SILICA_ETCHING, ZINC_OXIDE_CHLORINATION);
    }

    private SemiconductorReactions() {}
}
