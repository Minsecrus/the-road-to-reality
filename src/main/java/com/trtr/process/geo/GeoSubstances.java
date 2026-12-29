package com.trtr.process.geo;

import java.util.Map;

import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 地质模块用到的矿物（docs/016 物质表）。按 id 惰性取用：别的模块已经登记了同名物质就直接用它的，
 * 没有才在第一次用到时登记，避免两个模块抢同一个 id。
 */
public final class GeoSubstances {
    private record Def(String formula, double meltK, double boilK, int color, double density) {}

    private static final double NA = Double.NaN;
    private static final Map<String, Def> DEFS = Map.ofEntries(
            Map.entry("sulfur", new Def("S", 388, 718, 0xe6d24a, 2.07)),
            Map.entry("phosphorus", new Def("P4", 317, 553, 0xe8e2c0, 1.82)),
            Map.entry("silver", new Def("Ag", 1235, 2435, 0xe4e6ea, 10.49)),
            Map.entry("gold", new Def("Au", 1337, 3243, 0xf2c744, 19.3)),
            Map.entry("platinum", new Def("Pt", 2041, 4098, 0xd2cdbc, 21.45)),
            Map.entry("arsenic", new Def("As", NA, 887, 0x7a7d80, 5.73)),
            Map.entry("graphite", new Def("C", 3800, 4300, 0x33363a, 2.26)),
            Map.entry("cassiterite", new Def("SnO2", 1903, NA, 0x3b2f2a, 6.95)),
            Map.entry("pyrolusite", new Def("MnO2", NA, 808, 0x2b2b30, 5.03)),
            Map.entry("chalcopyrite", new Def("CuFeS2", 1223, NA, 0xc9a94a, 4.2)),
            Map.entry("pyrite", new Def("FeS2", NA, NA, 0xd8c56a, 5.0)),
            Map.entry("galena", new Def("PbS", 1391, NA, 0x8a8f98, 7.6)),
            Map.entry("sphalerite", new Def("ZnS", 1973, NA, 0x6a4a2a, 4.1)),
            Map.entry("cinnabar", new Def("HgS", NA, NA, 0xc0392b, 8.1)),
            Map.entry("acanthite", new Def("Ag2S", 1098, NA, 0x4a4a50, 7.2)),
            Map.entry("dolomite", new Def("CaMg(CO3)2", NA, NA, 0xe6dccb, 2.85)),
            Map.entry("siderite", new Def("FeCO3", NA, NA, 0xa98a5a, 3.9)),
            Map.entry("smithsonite", new Def("ZnCO3", NA, NA, 0xbfd8c8, 4.4)),
            Map.entry("goethite", new Def("FeO(OH)", NA, NA, 0x8a5a2a, 4.3)),
            Map.entry("gibbsite", new Def("Al(OH)3", NA, NA, 0xd8b8a0, 2.42)),
            Map.entry("sodium_chloride", new Def("NaCl", 1074, 1686, 0xf4f0ea, 2.16)),
            Map.entry("sylvite", new Def("KCl", 1043, 1693, 0xf0c8b8, 1.98)),
            Map.entry("gypsum", new Def("CaSO4(H2O)2", NA, NA, 0xf0ece4, 2.32)),
            Map.entry("anhydrite", new Def("CaSO4", 1733, NA, 0xe4e4e8, 2.96)),
            Map.entry("barite", new Def("BaSO4", 1853, NA, 0xeae6da, 4.5)),
            Map.entry("fluorite", new Def("CaF2", 1691, NA, 0xa58ad8, 3.18)),
            Map.entry("tricalcium_phosphate", new Def("Ca3(PO4)2", 1943, NA, 0xd8d0b8, 3.14)),
            Map.entry("chromite", new Def("FeCr2O4", 2450, NA, 0x2a2a2e, 4.8)),
            Map.entry("wolframite", new Def("FeWO4", NA, NA, 0x3a3030, 7.4)));

    /** 016 表里的物质；本模块之外没人登记时由这里登记。 */
    public static synchronized Substance get(String id) {
        Substance known = TRTRSubstances.byId(id);
        if (known != null) {
            return known;
        }
        Def def = DEFS.get(id);
        if (def == null) {
            throw new IllegalArgumentException("未知物质: " + id);
        }
        return TRTRSubstances.define(id, def.formula(), def.meltK(), def.boilK(), def.color(), def.density());
    }

    public static java.util.Set<String> ownIds() {
        return DEFS.keySet();
    }

    private GeoSubstances() {}
}
