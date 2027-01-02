package com.trtr.process;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chem.WaterChemistry;

/**
 * 天然的水里有什么，和水算不算干净（docs/058 水质）。纯数值，不依赖 Minecraft。
 *
 * <p>没有一条河是蒸馏水：水从石头里过，带走钙；下雨冲下来泥。这些是水本来就有的，不算污染，倒回去也不记账；
 * 可是它进了锅炉就结垢，进了滤床就堵。取水的时候按水从哪里来配上，见 {@code water.Waters}。
 */
public final class WaterQuality {
    /** 一升水里带着多少：bicarbonate、sulfate 是碳酸盐、硫酸盐那两半硬度，mol；silt 是泥，g。 */
    public record Raw(double bicarbonate, double sulfate, double silt) {
        /** 慢下来沉过以后：泥只剩 left 这么多。 */
        public Raw settled(double left) {
            return new Raw(bicarbonate, sulfate, silt * left < CLEAR ? 0 : silt * left);
        }
    }

    /** 河水、地下水、雨水积的池子，每升毫摩尔：世界河流的平均（Livingstone 1963）、常见的井水。石灰岩里的水有它两倍半。 */
    private static final double RIVER = 0.8e-3, GROUND = 2.0e-3, RAIN = 0.2e-3, LIMESTONE_TIMES = 2.5, SULFATE_PART = 0.25;
    /** 雨下透了的时候河里的泥，g/L。黄河那样的不在内。 */
    private static final double FLOOD_SILT = 0.6;
    /** 泥随水大得比水还快：含沙量同流量的一次半方成正比（一般河流的含沙量曲线 1～2）。 */
    private static final double SILT_POWER = 1.5;
    /** 少到这样就是清的，眼睛看不出来，g/L。 */
    private static final double CLEAR = 0.01;

    private static Raw hard(double bicarbonate, double lime, double silt) {
        double hard = bicarbonate * (1 + (LIMESTONE_TIMES - 1) * lime);
        return new Raw(hard, SULFATE_PART * hard, silt < CLEAR ? 0 : silt);
    }

    private static double flood(double wetness) {
        return Math.max(0, (wetness - Floods.USUAL) / (1 - Floods.USUAL));
    }

    /** 河水。雨越大越浑，也越淡；mud 是泥走到的那阵子有多湿，泥走在水前面。lime：附近的石头里石灰岩占几成。 */
    public static Raw river(double wetness, double mud, double lime) {
        return hard(RIVER * (1 - 0.5 * Math.min(1, flood(wetness))), lime, FLOOD_SILT * Math.pow(flood(mud), SILT_POWER));
    }

    /** 井水、泉水、矿坑水：清，硬。 */
    public static Raw ground(double lime) {
        return hard(GROUND, lime, 0);
    }

    /** 不通地下水的池子：雨水。 */
    public static Raw rain() {
        return hard(RAIN, 0, 0);
    }

    private static final Substance SILT = TRTRSubstances.KAOLINITE;

    /** 给取到的水配上天然就有的那些；已经溶着更多的不再加。 */
    public static Solution season(Solution water, Raw raw) {
        double litres = water.waterMb() / 1000;
        if (litres <= 0) return water;
        Mixture solutes = water.solutes();
        // Acid in it has eaten the alkali first.
        double bicarbonate = raw.bicarbonate * litres - Math.max(0, water.acidEquivalents()) / 2 - solutes.amountOf(WaterChemistry.CALCIUM_BICARBONATE), sulfate = raw.sulfate * litres - solutes.amountOf(FluidSubstances.ANHYDRITE);
        if (bicarbonate > 0) solutes = solutes.plus(WaterChemistry.CALCIUM_BICARBONATE, bicarbonate);
        if (sulfate > 0) solutes = solutes.plus(FluidSubstances.ANHYDRITE, sulfate);
        Solution seasoned = water.withSolutes(solutes);
        return raw.silt <= 0 ? seasoned : seasoned.withSuspended(water.suspended().plus(SILT, raw.silt * litres / SILT.molarMass()));
    }

    /** 天然水里本来就有的。 */
    public static boolean mineral(Substance substance) {
        return substance.equals(WaterChemistry.CALCIUM_BICARBONATE) || substance.equals(FluidSubstances.ANHYDRITE) || substance.equals(SILT);
    }

    /** 天然水里最多有这么多，g/L；多出来的是别人倒进去的。 */
    private static final double MOST_SALT = 1, MOST_SILT = 3;

    /** 去掉天然就有的那一份：倒回河里不算弄脏，舀进桶里也不记。 */
    public static Solution plain(Solution water) {
        if (water.solutes().isEmpty() && water.suspended().isEmpty()) return water;
        if (fresh(water)) return Solution.water(water.waterMb()).atTemperature(water.temperatureK());
        double litres = water.waterMb() / 1000;
        return water.withSolutes(less(water.solutes(), MOST_SALT * litres)).withSuspended(less(water.suspended(), MOST_SILT * litres));
    }

    /** 静下来以后：天然的那点泥沉到底了，溶着的还在。 */
    public static Solution settled(Solution water) {
        return water.suspended().isEmpty() ? water : water.withSuspended(less(water.suspended(), MOST_SILT * water.waterMb() / 1000));
    }

    private static Mixture less(Mixture mixture, double grams) {
        for (var entry : mixture.asMap().entrySet()) {
            if (mineral(entry.getKey())) mixture = mixture.plus(entry.getKey(), -Math.min(entry.getValue(), grams / entry.getKey().molarMass()));
        }
        return mixture;
    }

    /** 只有天然就有的那些：和一桶河水没有两样。 */
    public static boolean natural(Solution water) {
        if (water.waterMb() <= 0) return false;
        Solution plain = plain(water);
        return plain.solutes().totalMoles() < 1e-9 && plain.suspended().totalMoles() < 1e-9;
    }

    /** 软化、消毒以后留在水里也不碍事的盐，连天然的矿物一起，不超过这么多就算淡水，g/L（饮用水标准的溶解性总固体）。 */
    private static final double FRESH_SALT = 1;

    private static boolean harmless(Substance substance) {
        return mineral(substance) || substance.equals(FluidSubstances.SODIUM_BICARBONATE) || substance.equals(FluidSubstances.SODIUM_CARBONATE)
                || substance.equals(FluidSubstances.SODIUM_SULFATE) || substance.equals(FluidSubstances.SODIUM_CHLORIDE) || substance.equals(FluidSubstances.CALCIUM_CHLORIDE);
    }

    /** 清水：喝得，兑药、进炉子也行。有一点天然的矿物和泥不要紧，别的一概不许有。 */
    public static boolean fresh(Solution water) {
        if (water.waterMb() <= 0) return false;
        double grams = 0;
        for (var entry : water.solutes().asMap().entrySet()) {
            if (!harmless(entry.getKey())) return false;
            grams += entry.getValue() * entry.getKey().molarMass();
        }
        for (Substance substance : water.suspended().asMap().keySet()) {
            if (!substance.equals(SILT) && !substance.equals(TRTRSubstances.CALCIUM_CARBONATE) && !substance.equals(FluidSubstances.GYPSUM)) return false;
        }
        return grams <= FRESH_SALT * water.waterMb() / 1000 && turbidity(water) <= MOST_SILT;
    }

    /** 浑浊度，g/L。 */
    public static double turbidity(Solution water) {
        return water.waterMb() <= 0 ? 0 : 1000 * water.suspended().totalMass() / water.waterMb();
    }

    /**
     * 硬度，mol/L：溶着的钙，减去溶着的纯碱随时会沉掉的那些。什么都没记的水不知道从哪里来（拿桶舀的），按一般的河水算。
     */
    public static double hardness(Solution water) {
        if (water.waterMb() <= 0) return 0;
        Mixture solutes = water.solutes();
        double litres = water.waterMb() / 1000;
        double calcium = solutes.amountOf(WaterChemistry.CALCIUM_BICARBONATE) + solutes.amountOf(FluidSubstances.ANHYDRITE) + solutes.amountOf(FluidSubstances.CALCIUM_CHLORIDE)
                + solutes.amountOf(FluidSubstances.MAGNESIUM_CHLORIDE) + solutes.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE) + solutes.amountOf(FluidSubstances.CALCIUM_NITRATE);
        // Softened water shows it: every calcium taken out has left its soda behind.
        boolean softened = solutes.amountOf(FluidSubstances.SODIUM_BICARBONATE) > 0 || solutes.amountOf(FluidSubstances.SODIUM_SULFATE) > 0;
        if (calcium <= 0 && !softened) calcium = usualHardness() * litres;
        double soda = solutes.amountOf(FluidSubstances.SODIUM_CARBONATE) + solutes.amountOf(FluidSubstances.POTASSIUM_CARBONATE);
        return Math.max(0, calcium - soda) / litres;
    }

    /** 一般的河水有多硬，mol/L。 */
    public static double usualHardness() {
        return RIVER * (1 + SULFATE_PART);
    }

    private WaterQuality() {}
}
