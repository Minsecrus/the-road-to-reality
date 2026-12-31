package com.trtr.process.geo;

import java.util.Map;
import java.util.function.Supplier;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/** 岩石与燃料物品的默认成分（docs/015 化工矿物、燃料；docs/016 非计量物料）。单位 mol/件。 */
public final class GeoMaterials {
    private static final Map<String, Supplier<Mixture>> BY_ITEM = Map.ofEntries(
            Map.entry("trtr:rock_salt", () -> mix("sodium_chloride", 28, "anhydrite", 1, "silica", 1)),
            Map.entry("trtr:gypsum_rock", () -> mix("gypsum", 14, "calcium_carbonate", 1)),
            Map.entry("trtr:dolomite", () -> mix("dolomite", 14, "silica", 1)),
            Map.entry("trtr:kaolin", () -> mix("kaolinite", 10, "silica", 3)),
            Map.entry("trtr:fireclay", () -> mix("kaolinite", 9, "silica", 6)),
            Map.entry("trtr:laterite", () -> mix("goethite", 4, "gibbsite", 3, "kaolinite", 3, "silica", 3)),
            Map.entry("trtr:quartzite", () -> mix("silica", 30)),
            Map.entry("trtr:marble", () -> mix("calcium_carbonate", 27)),
            // 蛇纹岩：几乎全是蛇纹石（含水的硅酸镁），带一点铬铁矿
            Map.entry("trtr:serpentinite", () -> mix("serpentine", 9, "chromite", 0.05, "silica", 1)),
            // 石英砂（docs/015）：白沙几乎不含铁，出无色玻璃；原版的黄沙含铁，出绿玻璃（玻璃规则里已有）
            Map.entry("trtr:quartz_sand", () -> mix("silica", 6, "hematite", 0.003)),
            Map.entry("trtr:diatomite", () -> mix("silica", 6, "kaolinite", 0.2)),
            Map.entry("trtr:lignite", GeoMaterials::lignite),
            Map.entry("trtr:anthracite", GeoMaterials::anthracite));

    /** 褐煤：水分大、热值低。 */
    public static Mixture lignite() {
        return mix("carbon", 5, "hydrogen", 2.5, "water", 3, "pyrite", 0.05, "silica", 0.8);
    }

    /** 烟煤（016 非计量物料表）：C 8、挥发分折 H₂ 3、S 0.2（以黄铁矿 0.1 计）、灰分 SiO₂ 0.5。 */
    public static Mixture bituminous() {
        return mix("carbon", 8, "hydrogen", 3, "pyrite", 0.04, "silica", 0.5); // sulfur a little under 2% by weight, a common steam coal
    }

    /** 无烟煤：几乎没有挥发分。 */
    public static Mixture anthracite() {
        return mix("carbon", 11, "hydrogen", 0.6, "pyrite", 0.03, "silica", 0.5);
    }

    /** 没有默认成分的物品返回 null。 */
    public static Mixture ofItem(String itemId) {
        Supplier<Mixture> supplier = BY_ITEM.get(itemId);
        return supplier == null ? null : supplier.get();
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int index = 0; index < pairs.length; index += 2) {
            String id = (String) pairs[index];
            var substance = TRTRSubstances.byId(id) != null ? TRTRSubstances.byId(id) : GeoSubstances.get(id);
            mixture = mixture.plus(substance, ((Number) pairs[index + 1]).doubleValue());
        }
        return mixture;
    }

    private GeoMaterials() {}
}
