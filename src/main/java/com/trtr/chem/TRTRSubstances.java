package com.trtr.chem;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 基准物质（种子数据，docs/016）。后续改为 JSON 数据加载（ADR-003）。
 */
public final class TRTRSubstances {
    private TRTRSubstances() {}

    private static final Map<String, Substance> BY_ID = new java.util.concurrent.ConcurrentHashMap<>();

    // —— 单质与基础 ——
    public static final Substance CARBON = def("carbon", "C", 3800, 4300, 0x1a1a1a, 1.6);
    public static final Substance IRON = def("iron", "Fe", 1811, 3134, 0xd8d8d8, 7.87);
    public static final Substance COPPER = def("copper", "Cu", 1358, 2835, 0xc87d4a, 8.96);
    public static final Substance TIN = def("tin", "Sn", 505, 2875, 0xd9dde0, 7.29);

    // —— 气体 ——
    public static final Substance OXYGEN = def("oxygen", "O2", 54, 90, 0xaaccff);
    public static final Substance HYDROGEN = def("hydrogen", "H2", 14, 20, 0xdddddd);
    public static final Substance CARBON_MONOXIDE = def("carbon_monoxide", "CO", 68, 81, 0x99aacc);
    public static final Substance CARBON_DIOXIDE = def("carbon_dioxide", "CO2", Double.NaN, 195, 0xcccccc);
    public static final Substance SULFUR_DIOXIDE = def("sulfur_dioxide", "SO2", 201, 263, 0xd8d8a0);

    // —— 水 ——
    public static final Substance WATER = def("water", "H2O", 273, 373, 0x3a6ea5, 1.0);

    // —— 石灰循环（004#13）——
    public static final Substance CALCIUM_CARBONATE = def("calcium_carbonate", "CaCO3", 1612, Double.NaN, 0xf2f0e6, 2.71);
    public static final Substance CALCIUM_OXIDE = def("calcium_oxide", "CaO", 2854, 3125, 0xf5f5f5, 3.34);
    public static final Substance CALCIUM_HYDROXIDE = def("calcium_hydroxide", "Ca(OH)2", 851, Double.NaN, 0xf0f0f0, 2.21);
    public static final Substance SILICA = def("silica", "SiO2", 1986, 2503, 0xe8e4d8, 2.65);
    public static final Substance CALCIUM_SILICATE = def("calcium_silicate", "CaSiO3", 1817, Double.NaN, 0xdcd8cc, 2.9);

    // —— 铁矿与铜矿 ——
    public static final Substance HEMATITE = def("hematite", "Fe2O3", 1838, Double.NaN, 0x9c4a3a, 5.26);
    public static final Substance MAGNETITE = def("magnetite", "Fe3O4", 1870, Double.NaN, 0x2e2e34, 5.17);
    public static final Substance COPPER_OXIDE = def("copper_oxide", "CuO", 1599, Double.NaN, 0x3a3a3a, 6.31);
    public static final Substance CUPROUS_OXIDE = def("cuprous_oxide", "Cu2O", 1505, Double.NaN, 0x8c3b2e, 6.0);
    public static final Substance MALACHITE = def("malachite", "Cu2CO3(OH)2", Double.NaN, Double.NaN, 0x2f9e6e, 4.0);
    public static final Substance CHALCOCITE = def("chalcocite", "Cu2S", 1403, Double.NaN, 0x4a4e58, 5.6);
    public static final Substance TROILITE = def("troilite", "FeS", 1467, Double.NaN, 0x6b5d3f, 4.84);

    // —— 陶瓷（012）——
    public static final Substance KAOLINITE = def("kaolinite", "Al2Si2O5(OH)4", Double.NaN, Double.NaN, 0xb7a892, 2.6);
    public static final Substance METAKAOLIN = def("metakaolin", "Al2Si2O7", Double.NaN, Double.NaN, 0xb8643c, 2.5);
    public static final Substance MULLITE = def("mullite", "Al6Si2O13", 2110, Double.NaN, 0xd9cdb8, 3.1);

    // —— 木材的计量替身：只为配平木炭产量，不展开有机化学（ADR-004）——
    public static final Substance CELLULOSE = def("cellulose", "C6H10O5", Double.NaN, Double.NaN, 0xb08a52, 0.6);

    // —— 造渣与还原 ——
    public static final Substance SLAG = CALCIUM_SILICATE; // 造渣产物别名

    public static Substance byId(String id) {
        return BY_ID.get(id);
    }

    private static final Map<String, Substance> UNKNOWN = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 读存档用：登记过的照给；不认识的 id（拿掉了的附属模组、脚本）给一个占位的物质。它没有化学式，不参加反应，
     * 也称不出重量，但跟着料走，写回存档还是原来的 id 和数量，把模组装回来就又认得了。
     */
    public static Substance orUnknown(String id) {
        Substance known = BY_ID.get(id);
        return known != null ? known
                : UNKNOWN.computeIfAbsent(id, key -> new Substance(key, Formula.UNKNOWN, Double.NaN, Double.NaN, 0x808080));
    }

    public static Collection<Substance> all() {
        return Collections.unmodifiableCollection(BY_ID.values());
    }

    private static Substance def(String id, String formula, double meltK, double boilK, int color) {
        return def(id, formula, meltK, boilK, color, Double.NaN);
    }

    /** 模块登记自己的物质（docs/016）。id 全局唯一。 */
    public static Substance define(String id, String formula, double meltK, double boilK, int color, double density) {
        return def(id, formula, meltK, boilK, color, density);
    }

    /**
     * 同 define，但该 id 已被别的模块登记时直接返回已有的那个。
     * 供多个模块都会用到的物质（碳酸钾、纯碱等）使用，避免谁先登记的顺序问题。
     */
    public static Substance defineIfAbsent(String id, String formula, double meltK, double boilK, int color, double density) {
        Substance existing = BY_ID.get(id);
        return existing != null ? existing : def(id, formula, meltK, boilK, color, density);
    }

    private static Substance def(String id, String formula, double meltK, double boilK, int color, double density) {
        Substance substance = new Substance(id, Formula.parse(formula), meltK, boilK, color, density);
        if (BY_ID.put(id, substance) != null) {
            throw new IllegalStateException("重复的物质 id: " + id);
        }
        return substance;
    }
}
