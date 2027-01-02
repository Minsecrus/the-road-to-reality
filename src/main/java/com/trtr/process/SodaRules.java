package com.trtr.process;

import com.trtr.chem.ChemWorksReactions;
import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 纯碱的两条路线与下游（docs/014 M4b「纯碱」「烧碱、氯与漂白」）：
 * 路布兰的盐饼与黑灰、索尔维的碳化与蒸氨、苛化、韦尔登氯与漂白粉。
 * 文档"每 10 mol 纯碱"的投入数字是本类的常量，由 JUnit 场景断言。
 */
public final class SodaRules {
    // —— 物品的计量 ——
    /** 一件芒硝（盐饼）物品 = 2 mol Na2SO4。 */
    public static final double SALT_CAKE_MOL = 2;
    /** 一件纯碱物品 = 1 mol Na2CO3。 */
    public static final double SODA_MOL = 1;
    /** 一件烧碱物品 = 2 mol NaOH。 */
    public static final double CAUSTIC_MOL = 2;
    /** 一件漂白粉物品 = 1 mol Ca(ClO)2 + 1 mol CaCl2。 */
    public static final double BLEACH_MOL = 1;
    /** 一块硫化钙废渣方块 = 2 mol CaS（环境模块的 sulfide_waste）。 */
    public static final double SULFIDE_WASTE_MOL = 2;
    /** 一件盐 = 1 mol NaCl（生活模块的盐，成分由本模块补登）。 */
    public static final double SALT_MOL = 1;

    // —— 干法反应表：陶窑里烧盐饼料、黑灰料、小苏打 ——
    private static final ReactionRegistry KILN = new ReactionRegistry()
            .register(ChemWorksReactions.SALT_CAKE_SECOND)
            .register(ChemWorksReactions.BICARBONATE_CALCINATION)
            .register(ChemWorksReactions.LEBLANC_REDUCTION)
            .register(ChemWorksReactions.LEBLANC_EXCHANGE)
            .register(ChemWorksReactions.METAVANADATE_CALCINATION);

    public static ReactionRegistry kilnRegistry() {
        return KILN;
    }

    /** 窑温下烧透后的固体。 */
    public static Mixture kilnFire(Mixture charge, double temperatureK) {
        return KILN.settle(charge.atTemperature(temperatureK)).withoutGases().atTemperature(Heat.AMBIENT_K);
    }

    /** 同一次烧透放出的气体（HCl、CO2、水汽）。 */
    public static Mixture kilnGases(Mixture charge, double temperatureK) {
        Mixture settled = KILN.settle(charge.atTemperature(temperatureK));
        return settled.filter(substance -> settled.withoutGases().amountOf(substance) < settled.amountOf(substance));
    }

    // —— 路布兰 ——
    /** 一件黑灰料：1 芒硝 + 石灰石 + 煤粉，配成 Na2SO4 2、CaCO3 2、C 4.5。 */
    public static Mixture blackAshCharge() {
        return Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_SULFATE, SALT_CAKE_MOL)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, SALT_CAKE_MOL)
                .plus(TRTRSubstances.CARBON, 2 * SALT_CAKE_MOL + 0.5);
    }

    /** 黑灰：纯碱与硫化钙各 2 mol，剩一点炭。 */
    public static Mixture blackAsh() {
        return kilnFire(blackAshCharge(), 1300);
    }

    /** 文档表「每 10 mol 纯碱」（路布兰）：硫酸 10、盐 20、石灰石 10、煤 12 块。 */
    public static final double LEBLANC_SULFURIC_PER_10 = 10;
    public static final double LEBLANC_SALT_PER_10 = 20;
    public static final double LEBLANC_LIMESTONE_PER_10 = 10;
    public static final double LEBLANC_COAL_BLOCKS_PER_10 = 12;
    /** 每块烟煤 8 mol C（docs/016 混合物表）：12 块里 2.5 块是还原剂，其余是燃料。 */
    public static final double COAL_CARBON_MOL = 8;

    // —— 索尔维 ——
    /** 文档表「每 10 mol 纯碱」（索尔维）：盐 20、石灰石 10、焦炭 2 块、补氨 0.1。 */
    public static final double SOLVAY_SALT_PER_10 = 20;
    public static final double SOLVAY_LIMESTONE_PER_10 = 10;
    public static final double SOLVAY_COKE_BLOCKS_PER_10 = 2;
    public static final double SOLVAY_MAKEUP_AMMONIA_PER_10 = 0.1;
    /** 设计好的厂每循环漏掉的氨比例：20 mol 氨漏 0.5%，正是补氨 0.1。 */
    public static final double AMMONIA_LOSS_FRACTION = SOLVAY_MAKEUP_AMMONIA_PER_10 / SOLVAY_SALT_PER_10;
    /** 碳化塔的温度上限：高于 310 K 碳酸氢钠不析出。 */
    public static final double CARBONATION_MAX_K = 310;
    /**
     * 吸进一摩尔 CO2 放多少热，J：NaCl + NH3 + CO2 + H2O → NaHCO3 + NH4Cl，溶着的按水溶液的生成焓算（CRC）。
     * 一塔浓卤水吃饱要热上一百度，所以真的索尔维塔下半截全是冷却管。
     */
    public static final double CARBONATION_J_PER_MOL = 84_000;
    /** 碳化塔每秒处理的 CO2 mol。 */
    public static final double CARBONATION_MOL_PER_SECOND = 2;

    /** 碳化一步的结果：母液、析出的碳酸氢钠、用掉的 CO2。 */
    public record Carbonation(Solution liquor, Mixture crystals, double co2UsedMol) {}

    /**
     * 碳化塔一秒：氨盐水吸收 CO2，析出 NaHCO3，母液留 NH4Cl。
     * 液温高于 310 K 时什么也不发生（docs/014：要冷却）。
     */
    public static Carbonation carbonate(Solution liquor, double co2Mol) {
        Mixture none = Mixture.empty(liquor.temperatureK());
        if (liquor.temperatureK() > CARBONATION_MAX_K || co2Mol <= 0) {
            return new Carbonation(liquor, none, 0);
        }
        com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.SOLVAY_CARBONATION);
        double extent = Math.min(Math.min(co2Mol, CARBONATION_MOL_PER_SECOND),
                Math.min(liquor.solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE),
                        Math.min(liquor.solutes().amountOf(FluidSubstances.AMMONIA),
                                liquor.waterMb() / Solution.WATER_MOLAR_MASS)));
        if (extent <= 1e-9) {
            return new Carbonation(liquor, none, 0);
        }
        Solution next = liquor.withWater(liquor.waterMb() - extent * Solution.WATER_MOLAR_MASS)
                .plusSolute(FluidSubstances.SODIUM_CHLORIDE, -extent)
                .plusSolute(FluidSubstances.AMMONIA, -extent)
                .plusSolute(ChemWorksSubstances.AMMONIUM_CHLORIDE, extent)
                .plusSolute(FluidSubstances.SODIUM_BICARBONATE, extent);
        Solutions.Separation separated = Solutions.precipitate(next);
        return new Carbonation(separated.solution(), separated.solids(), extent);
    }

    // —— 漂白粉室 ——
    /** 漂白粉室的温度上限（bleaching_powder < 320 K）。 */
    public static final double BLEACH_MAX_K = 320;

    /** 氯气过石灰：返回转化的"反应次数"（每次 2 Ca(OH)2 + 2 Cl2 → 1 Ca(ClO)2 + 1 CaCl2）。 */
    public static double bleach(double limeMol, double chlorineMol, double temperatureK) {
        if (temperatureK >= BLEACH_MAX_K) {
            return 0;
        }
        double extent = Math.min(limeMol / 2, chlorineMol / 2);
        if (extent > 1e-9) com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.BLEACHING_POWDER);
        return extent;
    }

    /** 黑灰浸取后的残渣算不算一床硫化钙废渣。 */
    public static boolean sulfideWaste(Mixture residue) {
        return residue.amountOf(ChemWorksSubstances.CALCIUM_SULFIDE) + 1e-9 >= SULFIDE_WASTE_MOL;
    }

    /** 一批固体里某物质折合多少件（向下取整）。 */
    public static int items(Mixture solids, Substance substance, double molPerItem) {
        return (int) Math.floor(solids.amountOf(substance) / molPerItem + 1e-9);
    }

    private SodaRules() {}
}
