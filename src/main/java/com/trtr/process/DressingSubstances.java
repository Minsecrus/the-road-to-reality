package com.trtr.process;

import java.util.List;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 选矿模块用到的矿物（docs/016 硫化物、氧化物表）。这些 id 也会被地质、铅锌模块登记，
 * 所以一律先查后登记：谁先加载谁登记，另一方拿到同一个对象。
 */
public final class DressingSubstances {
    public static final Substance CHALCOPYRITE = shared("chalcopyrite", "CuFeS2", 1223, Double.NaN, 0xb9a23a, 4.2);
    public static final Substance PYRITE = shared("pyrite", "FeS2", Double.NaN, Double.NaN, 0xc9b458, 5.0);
    public static final Substance GALENA = shared("galena", "PbS", 1391, Double.NaN, 0x6e7480, 7.6);
    public static final Substance SPHALERITE = shared("sphalerite", "ZnS", 1973, Double.NaN, 0x6b4a2c, 4.1);
    public static final Substance LITHARGE = shared("litharge", "PbO", 1161, 1750, 0xd9a03a, 9.53);
    public static final Substance ZINC_OXIDE = shared("zinc_oxide", "ZnO", 2248, Double.NaN, 0xf2f2ea, 5.61);
    public static final Substance MAGNETITE = TRTRSubstances.MAGNETITE;

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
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

    public static List<Substance> all() {
        return List.of(CHALCOPYRITE, PYRITE, GALENA, SPHALERITE, LITHARGE, ZINC_OXIDE, MAGNETITE);
    }

    private DressingSubstances() {}
}
