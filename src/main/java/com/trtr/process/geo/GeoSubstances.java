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
            Map.entry("coulsonite", new Def("FeV2O4", 2020, NA, 0x3a3230, 5.2)),
            Map.entry("wolframite", new Def("FeWO4", NA, NA, 0x3a3030, 7.4)),
            // 后补的矿物。与别的模块同名的（冰晶石、盐类）数值相同，谁先用到谁登记。
            Map.entry("alunite", new Def("KAl3(SO4)2(OH)6", NA, NA, 0xe8dcd0, 2.75)),
            Map.entry("copper_selenide", new Def("Cu2Se", 1386, NA, 0x3c3a4a, 6.84)),
            Map.entry("molybdenite", new Def("MoS2", NA, NA, 0x8a94a8, 4.8)),
            Map.entry("scheelite", new Def("CaWO4", 1893, NA, 0xe8e0b8, 6.1)),
            Map.entry("garnierite", new Def("Ni3Si2O5(OH)4", NA, NA, 0x6fae5a, 3.2)),
            Map.entry("pentlandite", new Def("Fe9Ni9S16", NA, NA, 0xb8a060, 4.8)),
            Map.entry("borax", new Def("Na2B4O7(H2O)10", 1016, NA, 0xf4f4f0, 1.73)),
            Map.entry("cryolite", new Def("Na3AlF6", 1285, NA, 0xd2e6f2, 2.95)),
            Map.entry("calcium_nitrate", new Def("Ca(NO3)2", 834, NA, 0xe8e6dc, 2.5)),
            Map.entry("potassium_nitrate", new Def("KNO3", 607, NA, 0xf0f0ea, 2.11)),
            Map.entry("sodium_carbonate", new Def("Na2CO3", 1124, NA, 0xf8f8f8, 2.54)),
            Map.entry("sodium_sulfate", new Def("Na2SO4", 1157, NA, 0xf2f2f2, 2.66)),
            Map.entry("troilite", new Def("FeS", 1467, NA, 0x6a5a40, 4.75)),
            Map.entry("nickel_oxide", new Def("NiO", 2228, NA, 0x4a5a48, 6.67)),
            Map.entry("nickel", new Def("Ni", 1728, 3003, 0xd0c294, 8.90)),
            Map.entry("burnt_alum", new Def("KAl(SO4)2", 1150, NA, 0xf0f0f0, 2.75)),
            Map.entry("alum", new Def("KAl(SO4)2(H2O)12", 365, NA, 0xf4f6f8, 1.76)),
            Map.entry("alumina", new Def("Al2O3", 2345, 3250, 0xf4f4f0, 3.95)),
            Map.entry("tungsten_trioxide", new Def("WO3", 1746, NA, 0xd8d040, 7.16)),
            Map.entry("calcium_chloride", new Def("CaCl2", 1045, NA, 0xf6f6f6, 2.15)),
            Map.entry("hydrochloric_acid", new Def("HCl", 159, 188, 0xe8f0d8, NA)),
            // 占着闪锌矿晶格的锗、铟、镓：没有自己的矿，按闪锌矿的密度跟着走（semiconductor 模块）
            Map.entry("germanium_sulfide", new Def("GeS2", NA, NA, 0x8a8070, 4.1)),
            Map.entry("indium_sulfide", new Def("In2S3", NA, NA, 0x9a5a3a, 4.1)),
            Map.entry("gallium_sulfide", new Def("Ga2S3", NA, NA, 0xc8c090, 4.1)),
            // 收尾轮：蛇纹岩的蛇纹石、氧化带的蓝铜矿
            Map.entry("serpentine", new Def("Mg3Si2O5(OH)4", NA, NA, 0x5e8a5a, 2.55)),
            Map.entry("azurite", new Def("Cu3(CO3)2(OH)2", NA, NA, 0x2a52be, 3.8)),
            // 铀矿，数值同 chem.Uranium
            Map.entry("pitchblende", new Def("U3O8", NA, NA, 0x2a2c30, 8.4)),
            Map.entry("carnotite", new Def("K2(UO2)2(VO4)2(H2O)3", NA, NA, 0xe6c832, 4.7)),
            Map.entry("radium_barite", new Def("BaSO4", 1853, NA, 0xe4dcc8, 4.5)));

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
