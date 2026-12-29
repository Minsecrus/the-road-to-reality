package com.trtr.chem;

import java.util.List;

/**
 * 流体模块的物质（docs/016）：盐、酸、碱和几种气体。
 * 016 里已列出、可能被别的模块先登记的 id 用 {@link #shared} 取，避免重复登记。
 */
public final class FluidSubstances {
    public static final Substance SODIUM_CHLORIDE = shared("sodium_chloride", "NaCl", 1074, Double.NaN, 0xf4f4f4, 2.16);
    public static final Substance POTASSIUM_NITRATE = shared("potassium_nitrate", "KNO3", 607, Double.NaN, 0xf0f0ea, 2.11);
    public static final Substance CALCIUM_NITRATE = shared("calcium_nitrate", "Ca(NO3)2", 834, Double.NaN, 0xe8e6dc, 2.5);
    public static final Substance SODIUM_SULFATE = shared("sodium_sulfate", "Na2SO4", 1157, Double.NaN, 0xf2f2f2, 2.66);
    public static final Substance COPPER_SULFATE = shared("copper_sulfate", "CuSO4", Double.NaN, Double.NaN, 0x2a6fd6, 3.6);
    public static final Substance FERROUS_SULFATE = shared("ferrous_sulfate", "FeSO4", Double.NaN, Double.NaN, 0x8fc9a0, 3.65);
    public static final Substance LEAD_SULFATE = shared("lead_sulfate", "PbSO4", 1360, Double.NaN, 0xf0f0f0, 6.29);
    public static final Substance GYPSUM = shared("gypsum", "CaSO4(H2O)2", Double.NaN, Double.NaN, 0xeeeae0, 2.32);
    public static final Substance ANHYDRITE = shared("anhydrite", "CaSO4", 1733, Double.NaN, 0xe6e6e6, 2.96);
    public static final Substance CALCIUM_CHLORIDE = shared("calcium_chloride", "CaCl2", 1045, Double.NaN, 0xf6f6f6, 2.15);
    public static final Substance MAGNESIUM_CHLORIDE = shared("magnesium_chloride", "MgCl2", 987, Double.NaN, 0xf2f4f4, 2.32);
    public static final Substance CUPRIC_CHLORIDE = shared("cupric_chloride", "CuCl2", 771, Double.NaN, 0x3fa58c, 3.39);
    public static final Substance SODIUM_CARBONATE = shared("sodium_carbonate", "Na2CO3", 1124, Double.NaN, 0xf8f8f8, 2.54);
    public static final Substance SODIUM_BICARBONATE = shared("sodium_bicarbonate", "NaHCO3", Double.NaN, Double.NaN, 0xfafafa, 2.2);
    public static final Substance POTASSIUM_CARBONATE = shared("potassium_carbonate", "K2CO3", 1164, Double.NaN, 0xeeeee6, 2.43);
    public static final Substance SODIUM_HYDROXIDE = shared("sodium_hydroxide", "NaOH", 591, Double.NaN, 0xf4f4f4, 2.13);
    public static final Substance POTASSIUM_HYDROXIDE = shared("potassium_hydroxide", "KOH", 633, Double.NaN, 0xf2f2f2, 2.04);
    /** 明矾：溶解度随温度变化极大，重结晶的典型对象。 */
    public static final Substance ALUM = shared("alum", "KAl(SO4)2(H2O)12", 365, Double.NaN, 0xf4f6f8, 1.76);
    public static final Substance SULFURIC_ACID = shared("sulfuric_acid", "H2SO4", 283, 610, 0xd8d2a8, 1.83);
    /** 氯化氢：气体；溶在水里就是盐酸。 */
    public static final Substance HYDROCHLORIC_ACID = shared("hydrochloric_acid", "HCl", 159, 188, 0xe8f0d8, Double.NaN);
    public static final Substance NITRIC_ACID = shared("nitric_acid", "HNO3", 231, 356, 0xe8dc9a, 1.51);
    public static final Substance SULFUR_TRIOXIDE = shared("sulfur_trioxide", "SO3", 290, 318, 0xf0f0f0, Double.NaN);
    public static final Substance AMMONIA = shared("ammonia", "NH3", 195, 240, 0xd8e8f0, Double.NaN);
    public static final Substance CHLORINE = shared("chlorine", "Cl2", 172, 239, 0xc8d86a, Double.NaN);
    public static final Substance NITROGEN = shared("nitrogen", "N2", 63, 77, 0xdde4ee, Double.NaN);
    public static final Substance LEAD = shared("lead", "Pb", 600, 2022, 0x6c7078, 11.34);

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        Substance existing = TRTRSubstances.byId(id);
        return existing != null ? existing : TRTRSubstances.define(id, formula, meltK, boilK, color, density);
    }

    public static List<Substance> all() {
        return List.of(SODIUM_CHLORIDE, POTASSIUM_NITRATE, CALCIUM_NITRATE, SODIUM_SULFATE, COPPER_SULFATE,
                FERROUS_SULFATE, LEAD_SULFATE, GYPSUM, ANHYDRITE, CALCIUM_CHLORIDE, MAGNESIUM_CHLORIDE,
                CUPRIC_CHLORIDE, SODIUM_CARBONATE, SODIUM_BICARBONATE, POTASSIUM_CARBONATE, SODIUM_HYDROXIDE,
                POTASSIUM_HYDROXIDE, ALUM, SULFURIC_ACID, HYDROCHLORIC_ACID, NITRIC_ACID, SULFUR_TRIOXIDE,
                AMMONIA, CHLORINE, NITROGEN, LEAD);
    }

    private FluidSubstances() {}
}
