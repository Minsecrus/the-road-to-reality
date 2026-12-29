package com.trtr.process;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 耐蚀表（docs/017「耐蚀」）：容器、管道材质 × 所装物质的类别 → 可用、缓慢腐蚀、渗漏、蚀穿。
 * 表是数据；{@link #classify} 把一份溶液归到表的列上，{@link #rating} 取最坏的一格。
 */
public final class MaterialCompatibility {
    public enum Material {
        WOOD(370), EARTHENWARE(1300), GLAZED(1300), GLASS(800), BOROSILICATE(1050), COPPER(1300), LEAD(550),
        IRON(1400), CAST_IRON(1400), STAINLESS(1300), PLATINUM(2000), GRAPHITE(3000), GALVANIZED(600);

        private final double maxTemperatureK;

        Material(double maxTemperatureK) {
            this.maxTemperatureK = maxTemperatureK;
        }

        /** 最高使用温度 K。 */
        public double maxTemperatureK() {
            return maxTemperatureK;
        }
    }

    /** 表的列，顺序与 docs/017 一致。 */
    public enum Content {
        WATER, BRINE, DILUTE_SULFURIC, CONCENTRATED_SULFURIC, HYDROCHLORIC, NITRIC, HYDROFLUORIC, CAUSTIC,
        WET_CHLORINE, DRY_CHLORINE, AMMONIA_WATER, MOLTEN_SALT
    }

    /** 由轻到重。SEEP：素陶渗水，漏液但不坏。 */
    public enum Rating { OK, SEEP, SLOW, FAIL }

    /** 铜装浓硫酸：热了才蚀穿。 */
    public static final double HOT_ACID_K = 450;
    /** 铁装硝酸：浓的钝化，稀的蚀穿。 */
    public static final double PASSIVATING_NITRIC = 0.65;
    /** 酸、碱、盐低于这个浓度（mol/L）不算数。 */
    public static final double TRACE = 0.01;
    public static final double BRINE_FROM = 0.1;

    // O 可用，S 缓慢腐蚀，P 渗，X 蚀穿，H 热时蚀穿，C 浓可用稀蚀穿
    private static final Map<Material, String> ROWS = new EnumMap<>(Material.class);

    static {
        ROWS.put(Material.WOOD,         "OOSXSXXSXXOX");
        ROWS.put(Material.EARTHENWARE,  "PPPPPPXSPOPX");
        ROWS.put(Material.GLAZED,       "OOOOOOXSOOOX");
        ROWS.put(Material.GLASS,        "OOOOOOXSOOOX");
        ROWS.put(Material.BOROSILICATE, "OOOOOOXSOOOX");
        ROWS.put(Material.COPPER,       "OSOHSXSOXOXX");
        ROWS.put(Material.LEAD,         "OOOXSXOSSOOX");
        ROWS.put(Material.IRON,         "SSXOXCXOXOOO");
        ROWS.put(Material.CAST_IRON,    "SSXOXXXOXOOO");
        ROWS.put(Material.STAINLESS,    "OSSSXOXOXOOS");
        ROWS.put(Material.PLATINUM,     "OOOOOOOOOOOS");
        ROWS.put(Material.GRAPHITE,     "OOOOOSOOOOOO");
        ROWS.put(Material.GALVANIZED,   "OSXXXXXXXOOX");
    }

    /** 表里的一格，不看温度和浓度的附加条件（H、C 按最坏算）。 */
    public static Rating cell(Material material, Content content) {
        return rating(material, content, Double.MAX_VALUE, 0);
    }

    /**
     * 表里的一格。temperatureK 用于"铜装浓硫酸热时蚀穿"，nitricFraction（HNO3 质量分数）
     * 用于"铁装硝酸浓可稀不可"。
     */
    public static Rating rating(Material material, Content content, double temperatureK, double nitricFraction) {
        return switch (ROWS.get(material).charAt(content.ordinal())) {
            case 'O' -> Rating.OK;
            case 'S' -> Rating.SLOW;
            case 'P' -> Rating.SEEP;
            case 'H' -> temperatureK >= HOT_ACID_K ? Rating.FAIL : Rating.OK;
            case 'C' -> nitricFraction >= PASSIVATING_NITRIC ? Rating.OK : Rating.FAIL;
            default -> Rating.FAIL;
        };
    }

    private static double molar(Solution solution, String id) {
        Substance substance = TRTRSubstances.byId(id);
        return substance == null ? 0 : solution.concentration(substance);
    }

    /** 一份溶液落在表的哪几列上。空溶液不落在任何一列。 */
    public static Set<Content> classify(Solution solution) {
        Set<Content> classes = EnumSet.noneOf(Content.class);
        if (solution.isEmpty()) {
            return classes;
        }
        if (molar(solution, "sulfuric_acid") > TRACE) {
            classes.add(solution.isConcentratedSulfuric() ? Content.CONCENTRATED_SULFURIC : Content.DILUTE_SULFURIC);
        }
        if (molar(solution, "hydrochloric_acid") > TRACE) classes.add(Content.HYDROCHLORIC);
        if (molar(solution, "nitric_acid") > TRACE) classes.add(Content.NITRIC);
        if (molar(solution, "hydrofluoric_acid") > TRACE) classes.add(Content.HYDROFLUORIC);
        if (molar(solution, "sodium_hydroxide") + molar(solution, "potassium_hydroxide") > TRACE) classes.add(Content.CAUSTIC);
        if (molar(solution, "chlorine") > TRACE) classes.add(Content.WET_CHLORINE);
        if (molar(solution, "ammonia") > TRACE) classes.add(Content.AMMONIA_WATER);
        if (molar(solution, "sodium_chloride") + molar(solution, "magnesium_chloride")
                + molar(solution, "calcium_chloride") > BRINE_FROM) {
            classes.add(Content.BRINE);
        }
        if (classes.isEmpty() && solution.waterMb() > 0) {
            classes.add(Content.WATER);
        }
        return classes;
    }

    /** 这种材质装这份溶液：各列里最坏的一格。 */
    public static Rating rating(Material material, Solution solution) {
        Rating worst = Rating.OK;
        double nitric = solution.massFraction(FluidSubstances.NITRIC_ACID);
        for (Content content : classify(solution)) {
            Rating rating = rating(material, content, solution.temperatureK(), nitric);
            if (rating.compareTo(worst) > 0) {
                worst = rating;
            }
        }
        return worst;
    }

    private MaterialCompatibility() {}
}
