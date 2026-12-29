package com.trtr.chem;

import static com.trtr.chem.FluidSubstances.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 溶解度表（docs/018「溶液」）：g / 100 g 水，给出 293 K 与 373 K 两点，中间线性内插，两端截平。
 * 不在表里的物质不溶。酸与水任意混溶。模块可以用 {@link #register} 追加自己的物质。
 */
public final class Solubility {
    public static final double COLD_K = 293;
    public static final double HOT_K = 373;

    /** @param cold 293 K 的溶解度；hot 373 K 的；任一为正无穷表示混溶。 */
    public record Entry(double cold, double hot, boolean deliquescent) {}

    /** 结晶时带结晶水的物质：溶液里的无水物 ↔ 析出的水合物。 */
    public record Hydrate(Substance dissolved, Substance crystal, int waters) {}

    private static final Map<Substance, Entry> TABLE = new LinkedHashMap<>();
    private static final Map<Substance, Hydrate> BY_DISSOLVED = new LinkedHashMap<>();
    private static final Map<Substance, Hydrate> BY_CRYSTAL = new LinkedHashMap<>();

    static {
        // docs/018 的数据
        register(POTASSIUM_NITRATE, 32, 246);
        register(SODIUM_CHLORIDE, 36, 39);
        register(COPPER_SULFATE, 21, 75);
        register(SODIUM_CARBONATE, 22, 45);
        register(SODIUM_BICARBONATE, 10, 10);
        register(ALUM, 6, 150);
        register(TRTRSubstances.CALCIUM_HYDROXIDE, 0.17, 0.08);
        register(ANHYDRITE, 0.2, 0.2);
        // 本模块的反应和流程用得上的其余几种
        register(POTASSIUM_CARBONATE, 111, 156);
        register(CALCIUM_NITRATE, 129, 363);
        register(SODIUM_SULFATE, 19, 42);
        register(FERROUS_SULFATE, 26, 40);
        register(SODIUM_HYDROXIDE, 109, 340, true);
        register(POTASSIUM_HYDROXIDE, 112, 178, true);
        register(MAGNESIUM_CHLORIDE, 54, 73, true);
        register(CALCIUM_CHLORIDE, 74, 159, true);
        register(CUPRIC_CHLORIDE, 73, 107);
        // 酸：混溶
        register(SULFURIC_ACID, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        register(NITRIC_ACID, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        // 溶于水的气体（吸收塔）
        register(HYDROCHLORIC_ACID, 72, 56);
        register(AMMONIA, 53, 7);
        register(TRTRSubstances.SULFUR_DIOXIDE, 11, 2);
        register(CHLORINE, 0.7, 0.2);
        registerHydrate(ANHYDRITE, GYPSUM, 2);
    }

    public static void register(Substance substance, double cold, double hot) {
        register(substance, cold, hot, false);
    }

    /** deliquescent：潮解，露天晒不干（苦卤里的 MgCl2）。 */
    public static void register(Substance substance, double cold, double hot, boolean deliquescent) {
        TABLE.put(substance, new Entry(cold, hot, deliquescent));
    }

    public static void registerHydrate(Substance dissolved, Substance crystal, int waters) {
        Hydrate hydrate = new Hydrate(dissolved, crystal, waters);
        BY_DISSOLVED.put(dissolved, hydrate);
        BY_CRYSTAL.put(crystal, hydrate);
    }

    public static boolean isSoluble(Substance substance) {
        return TABLE.containsKey(substance);
    }

    public static boolean isDeliquescent(Substance substance) {
        Entry entry = TABLE.get(substance);
        return entry != null && entry.deliquescent();
    }

    /** 水合物晶体对应的记录（石膏 → 无水硫酸钙 + 2 水）；没有返回 null。 */
    public static Hydrate hydrateOfCrystal(Substance crystal) {
        return BY_CRYSTAL.get(crystal);
    }

    /** 溶质析出时的水合记录；没有返回 null。 */
    public static Hydrate hydrateOfDissolved(Substance dissolved) {
        return BY_DISSOLVED.get(dissolved);
    }

    /** g / 100 g 水；不溶为 0，混溶为正无穷。 */
    public static double gramsPer100g(Substance substance, double temperatureK) {
        Entry entry = TABLE.get(substance);
        if (entry == null) {
            return 0;
        }
        if (Double.isInfinite(entry.cold())) {
            return Double.POSITIVE_INFINITY;
        }
        double t = Math.max(0, Math.min(1, (temperatureK - COLD_K) / (HOT_K - COLD_K)));
        return entry.cold() + (entry.hot() - entry.cold()) * t;
    }

    /** 这么多水在该温度下最多溶多少 mol。 */
    public static double maxMoles(Substance substance, double waterMb, double temperatureK) {
        double grams = gramsPer100g(substance, temperatureK);
        if (Double.isInfinite(grams)) {
            return Double.POSITIVE_INFINITY;
        }
        return grams * Math.max(0, waterMb) / 100.0 / substance.molarMass();
    }

    /** 让 moles 的溶质保持溶解所需的最少水量 mB。 */
    public static double waterToDissolve(Substance substance, double moles, double temperatureK) {
        double grams = gramsPer100g(substance, temperatureK);
        if (Double.isInfinite(grams)) {
            return 0;
        }
        return grams <= 0 ? Double.POSITIVE_INFINITY : moles * substance.molarMass() * 100.0 / grams;
    }

    private Solubility() {}
}
