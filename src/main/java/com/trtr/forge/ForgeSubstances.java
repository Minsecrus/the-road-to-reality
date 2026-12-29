package com.trtr.forge;

import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/** 锻造用到的物质（docs/016 已列）。别的模块可能也要登记同一种渣，所以先查后登记。 */
public final class ForgeSubstances {
    /** 铁橄榄石：块炼渣。 */
    public static final Substance FAYALITE = getOrDefine("fayalite", "Fe2SiO4", 1478, Double.NaN, 0x3b3a36, 4.39);

    private static Substance getOrDefine(String id, String formula, double meltK, double boilK, int color, double density) {
        Substance existing = TRTRSubstances.byId(id);
        if (existing != null) {
            return existing;
        }
        try {
            return TRTRSubstances.define(id, formula, meltK, boilK, color, density);
        } catch (IllegalStateException raced) {
            return TRTRSubstances.byId(id);
        }
    }

    static void bootstrap() {}

    private ForgeSubstances() {}
}
