package com.trtr.chem;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 标准生成焓，298 K，kJ/mol（CRC 手册、NIST，矿物用 Robie 与 Hemingway 1995）。反应吸热还是放热、多少，都从这里减出来，
 * 不另给每条反应写一个数。水取水汽：炉子里生成的水都跟着烟走。查不到的物质不编，它参加的反应就不计热。
 */
public final class Enthalpies {
    private static final Map<String, Double> KJ = new ConcurrentHashMap<>();

    private static void put(Object... pairs) {
        for (int i = 0; i < pairs.length; i += 2) KJ.put((String) pairs[i], ((Number) pairs[i + 1]).doubleValue());
    }

    static {
        for (String element : new String[] {"oxygen", "nitrogen", "hydrogen", "chlorine", "carbon", "sulfur", "phosphorus", "silicon", "copper", "iron", "tin", "lead",
                "zinc", "silver", "gold", "platinum", "nickel", "cobalt", "manganese", "chromium", "vanadium", "tungsten", "molybdenum", "aluminum", "magnesium", "sodium",
                "calcium", "mercury", "selenium", "bismuth", "antimony", "titanium"}) KJ.put(element, 0.0);
        // 气体和燃料
        put("carbon_dioxide", -393.5, "carbon_monoxide", -110.5, "water", -241.8, "sulfur_dioxide", -296.8, "sulfur_trioxide", -395.7, "methane", -74.6,
                "ammonia", -45.9, "hydrochloric_acid", -92.3, "hydrogen_sulfide", -20.6, "nitric_oxide", 91.3, "nitrogen_dioxide", 33.2, "cellulose", -963);
        // 石灰、黏土、玻璃、渣
        put("calcium_carbonate", -1206.9, "calcium_oxide", -634.9, "calcium_hydroxide", -985.2, "silica", -910.7, "calcium_silicate", -1634.9,
                "kaolinite", -4119.0, "metakaolin", -3440, "mullite", -6816, "alumina", -1675.7, "gibbsite", -1293.1, "dolomite", -2324.5,
                "magnesium_oxide", -601.6, "magnesium_carbonate", -1095.8, "anhydrite", -1434.5, "gypsum", -2022.6, "calcium_sulfide", -482.4,
                "sodium_carbonate", -1130.7, "potassium_carbonate", -1151.0, "sodium_silicate", -1554.9, "potassium_silicate", -1548.1,
                "borax", -6288.6, "boron_trioxide", -1273.5, "sodium_chloride", -411.2, "sodium_hydroxide", -425.8, "sodium_sulfide", -364.8,
                "tricalcium_phosphate", -4120.8, "phosphorus_pentoxide", -1492, "silicon_carbide", -71.6, "fluorite", -1228.0);
        // 铜
        put("malachite", -1051.4, "azurite", -1632.2, "copper_oxide", -157.3, "cuprous_oxide", -168.6, "chalcocite", -79.5, "covellite", -53.1,
                "chalcopyrite", -190.4, "copper_sulfate", -771.4, "copper_selenide", -59.4);
        // 铁、锰、铬、钒、钨、钼
        put("hematite", -824.2, "magnetite", -1115.7, "wustite", -272.0, "goethite", -562.9, "siderite", -755.9, "fayalite", -1478.2, "troilite", -101.0,
                "pyrite", -171.5, "ferrous_sulfate", -928.4, "ilmenite", -1232.0, "pyrolusite", -520.0, "manganic_oxide", -959.0, "manganous_oxide", -385.2,
                "chromite", -1445.5, "chromia", -1134.7, "vanadium_pentoxide", -1550.6, "tungsten_trioxide", -842.9, "tungstic_acid", -1131.8,
                "wolframite", -1154.8, "scheelite", -1645.2, "molybdenite", -271.8, "molybdenum_trioxide", -745.1, "nickel_oxide", -239.3, "rutile", -944.0);
        // 铅、锌、锡、汞、砷
        put("galena", -98.3, "litharge", -217.3, "cerussite", -699.2, "sphalerite", -204.1, "zinc_oxide", -350.5, "smithsonite", -817.0, "zinc_sulfate", -982.8,
                "cassiterite", -577.6, "cinnabar", -54.3, "arsenopyrite", -41.8, "arsenic_trioxide", -657.4, "barite", -1473.2, "barium_sulfide", -460.0,
                "barium_oxide", -548.0, "barium_peroxide", -634.3, "barium_carbonate", -1213.0);
    }

    /** 扩展点：别的模块报自己那种物质的生成焓，kJ/mol。 */
    public static void register(Substance substance, double kilojoules) {
        KJ.put(substance.id(), kilojoules);
    }

    /** 一种物质的生成焓，J/mol；不知道是 NaN。 */
    public static double formation(Substance substance) {
        Double known = KJ.get(substance.id());
        return known == null ? Double.NaN : known * 1000;
    }

    /** before 变成 after 要吸多少热，J；放热是负的。变了量的物质里有一种不知道，就当没有热（0）。 */
    public static double absorbed(Mixture before, Mixture after) {
        double joules = 0;
        for (Substance each : after.components()) {
            double change = after.amountOf(each) - before.amountOf(each);
            if (Math.abs(change) > 1e-12) joules += change * formation(each);
        }
        for (Substance each : before.components()) {
            if (!after.contains(each)) joules -= before.amountOf(each) * formation(each);
        }
        return Double.isNaN(joules) ? 0 : joules;
    }

    /**
     * 一件东西在窑里烧了一回：只知道烧前烧后的固体，跑掉的碳、氢、硫当作烧成了二氧化碳、水汽、二氧化硫，氧由空气补，
     * 照这样算要吸多少热，J。石灰岩烧成石灰是吸热，硫化矿焙烧是放热。
     */
    public static double fired(Mixture before, Mixture after) {
        Mixture closed = after.plus(TRTRSubstances.CARBON_DIOXIDE, lost(before, after, Element.C)).plus(TRTRSubstances.WATER, lost(before, after, Element.H) / 2)
                .plus(TRTRSubstances.SULFUR_DIOXIDE, lost(before, after, Element.S));
        return absorbed(before, closed);
    }

    private static double lost(Mixture before, Mixture after, Element element) {
        return Math.max(0, atoms(before, element) - atoms(after, element));
    }

    private static double atoms(Mixture mixture, Element element) {
        double total = 0;
        for (var entry : mixture.asMap().entrySet()) total += entry.getValue() * entry.getKey().formula().atoms().getOrDefault(element, 0);
        return total;
    }

    private Enthalpies() {}
}
