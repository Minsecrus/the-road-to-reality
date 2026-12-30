package com.trtr.process.geo;

import java.util.List;

import com.trtr.chem.Reaction;
import com.trtr.chem.TRTRSubstances;

/**
 * 后补的几种矿物怎样变成能用的东西（docs/015 化工矿物表、docs/016）：明矾石焙烧后水浸得明矾，白钨矿酸分解得三氧化钨，
 * 硅镁镍矿和镍黄铁矿焙烧成氧化镍再用炭还原。全部配平，写在 016 的表里。
 */
public final class GeoReactions {
    private static Reaction.Condition above(double kelvin) {
        return new Reaction.Condition(kelvin, Double.MAX_VALUE, null);
    }

    private static final Reaction.Condition AQUEOUS = new Reaction.Condition(273, 373, null);

    /** 2KAl3(SO4)2(OH)6 → 2KAl(SO4)2 + 2Al2O3 + 6H2O，窑 800 K 以上。 */
    public static final Reaction ALUNITE_ROASTING = Reaction.of("alunite_roasting")
            .reactant(GeoSubstances.get("alunite"), 2)
            .product(GeoSubstances.get("burnt_alum"), 2).product(GeoSubstances.get("alumina"), 2).product(TRTRSubstances.WATER, 6)
            .condition(above(800)).build();
    /** KAl(SO4)2 + 12H2O → KAl(SO4)2·12H2O，焙砂泡水。 */
    public static final Reaction ALUM_HYDRATION = Reaction.of("alum_hydration")
            .reactant(GeoSubstances.get("burnt_alum"), 1).reactant(TRTRSubstances.WATER, 12)
            .product(GeoSubstances.get("alum"), 1).condition(AQUEOUS).build();
    /** CaWO4 + 2HCl → WO3 + CaCl2 + H2O，盐酸分解白钨矿（钨酸灼烧后按 WO3 计）。 */
    public static final Reaction SCHEELITE_DIGESTION = Reaction.of("scheelite_digestion")
            .reactant(GeoSubstances.get("scheelite"), 1).reactant(GeoSubstances.get("hydrochloric_acid"), 2)
            .product(GeoSubstances.get("tungsten_trioxide"), 1).product(GeoSubstances.get("calcium_chloride"), 1)
            .product(TRTRSubstances.WATER, 1).condition(AQUEOUS).build();
    /** Ni3Si2O5(OH)4 → 3NiO + 2SiO2 + 2H2O，窑 900 K 以上。 */
    public static final Reaction GARNIERITE_ROASTING = Reaction.of("garnierite_roasting")
            .reactant(GeoSubstances.get("garnierite"), 1)
            .product(GeoSubstances.get("nickel_oxide"), 3).product(TRTRSubstances.SILICA, 2).product(TRTRSubstances.WATER, 2)
            .condition(above(900)).build();
    /** 4Fe9Ni9S16 + 109O2 → 36NiO + 18Fe2O3 + 64SO2，焙烧 900 K 以上。 */
    public static final Reaction PENTLANDITE_ROASTING = Reaction.of("pentlandite_roasting")
            .reactant(GeoSubstances.get("pentlandite"), 4).reactant(TRTRSubstances.OXYGEN, 109)
            .product(GeoSubstances.get("nickel_oxide"), 36).product(TRTRSubstances.HEMATITE, 18)
            .product(TRTRSubstances.SULFUR_DIOXIDE, 64).condition(above(900)).build();
    /** NiO + C → Ni + CO，坩埚 1300 K 以上（016 nickel_reduction）。 */
    public static final Reaction NICKEL_REDUCTION = Reaction.of("nickel_reduction")
            .reactant(GeoSubstances.get("nickel_oxide"), 1).reactant(TRTRSubstances.CARBON, 1)
            .product(GeoSubstances.get("nickel"), 1).product(TRTRSubstances.CARBON_MONOXIDE, 1)
            .condition(above(1300)).build();

    /** Cu3(CO3)2(OH)2 → 3CuO + 2CO2 + H2O，窑和坩埚 620 K 以上（016 azurite_decomposition，与孔雀石同）。 */
    public static final Reaction AZURITE_DECOMPOSITION = Reaction.of("azurite_decomposition")
            .reactant(GeoSubstances.get("azurite"), 1)
            .product(TRTRSubstances.COPPER_OXIDE, 3).product(TRTRSubstances.CARBON_DIOXIDE, 2).product(TRTRSubstances.WATER, 1)
            .condition(above(620)).build();

    public static List<Reaction> all() {
        return List.of(ALUNITE_ROASTING, ALUM_HYDRATION, SCHEELITE_DIGESTION, GARNIERITE_ROASTING, PENTLANDITE_ROASTING, NICKEL_REDUCTION,
                AZURITE_DECOMPOSITION);
    }

    private GeoReactions() {}
}
