package com.trtr.process;

import java.util.Map;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 吸收（docs/018「溶液」填料塔）：气体自下而上穿过淋液。每格塔段吸收剩余可溶气体的 40%，
 * n 段共吸收 1 − 0.6ⁿ；溶进去的量不超过淋液的饱和量。吸收后在液相里反应（SO3 成硫酸）。
 */
public final class Absorption {
    public static final double PER_SEGMENT = 0.40;

    public record Pass(Solution liquid, Mixture exhaust, Mixture escaped) {}

    /** n 段塔吸收的比例。 */
    public static double fraction(int segments) {
        return 1 - Math.pow(1 - PER_SEGMENT, Math.max(0, segments));
    }

    /** 能被水吸收的气体：溶解度表里有的气体，以及遇水成酸的 SO3。 */
    public static boolean absorbable(Substance gas) {
        return gas.equals(FluidSubstances.SULFUR_TRIOXIDE)
                || (Solubility.isSoluble(gas) && gas.phaseAt(Solubility.COLD_K) == Substance.Phase.GAS);
    }

    /** 洗油最多吃进自身质量这么多的轻油（粗苯洗涤，docs/038；真实洗油带走约 2～3%，这里放宽到玩得动）。 */
    public static final double WASH_OIL_PICKUP = 0.05;
    /** 沸点在这之下的油算轻油（苯、甲苯）；之上的是洗油本身。 */
    public static final double LIGHT_OIL_K = 420;

    private static boolean lightOil(Substance substance) {
        return com.trtr.chem.Oils.isOil(substance) && substance.boilK() < LIGHT_OIL_K;
    }

    /** 淋液里洗油还装得下多少 mol 的这种轻油。 */
    private static double washRoom(Substance light, Solution liquid) {
        double washGrams = 0;
        double lightGrams = 0;
        for (Map.Entry<Substance, Double> entry : oilLayer(liquid).asMap().entrySet()) {
            double grams = entry.getValue() * entry.getKey().molarMass();
            if (lightOil(entry.getKey())) {
                lightGrams += grams;
            } else {
                washGrams += grams;
            }
        }
        return Math.max(0, (washGrams * WASH_OIL_PICKUP - lightGrams) / light.molarMass());
    }

    private static Mixture oilLayer(Solution liquid) {
        return com.trtr.chem.Oils.layer(liquid);
    }

    /**
     * 一批气体穿过塔。exhaust 是塔顶排出的尾气；escaped 是液相反应放出的气体，同样从塔顶走。
     * 没有淋液就什么也吸收不了。
     */
    public static Pass pass(Mixture gas, Solution liquid, int segments, ReactionRegistry registry) {
        Mixture none = Mixture.empty(gas.temperatureK());
        if ((liquid.waterMb() <= 0 && oilLayer(liquid).isEmpty()) || segments <= 0) {
            return new Pass(liquid, gas, none);
        }
        double fraction = fraction(segments);
        Mixture exhaust = gas;
        Solution result = liquid;
        for (Map.Entry<Substance, Double> entry : gas.asMap().entrySet()) {
            Substance substance = entry.getKey();
            if (substance.equals(TRTRSubstances.WATER) && liquid.isConcentratedSulfuric()) {
                double dried = entry.getValue() * fraction; // 浓硫酸干燥气体
                exhaust = exhaust.plus(substance, -dried);
                result = result.withWater(result.waterMb() + dried * Solution.WATER_MOLAR_MASS);
                continue;
            }
            if (lightOil(substance)) {
                // 洗油洗粗苯（docs/038）：轻油蒸气溶进淋下来的洗油层，到 WASH_OIL_PICKUP 为止。
                double washed = Math.min(entry.getValue() * fraction, washRoom(substance, result));
                if (washed > 0) {
                    exhaust = exhaust.plus(substance, -washed);
                    result = result.plusSolute(substance, washed);
                }
                continue;
            }
            if (!absorbable(substance) || substance.equals(FluidSubstances.CHLORINE) && liquid.isConcentratedSulfuric()) { // 氯不溶于浓硫酸
                continue;
            }
            double taken = entry.getValue() * fraction;
            if (Solubility.isSoluble(substance)) {
                double room = Solubility.maxMoles(substance, liquid.waterMb(), liquid.temperatureK())
                        - liquid.solutes().amountOf(substance);
                taken = Math.max(0, Math.min(taken, room));
            } else {
                // SO3: one water molecule each
                taken = Math.min(taken, liquid.waterMb() / Solution.WATER_MOLAR_MASS);
                // In water or weak acid part of it turns to an acid mist that no tower holds back (LateHazards.mistFraction).
                taken *= 1 - LateHazards.mistFraction(liquid.massFraction(FluidSubstances.SULFURIC_ACID));
            }
            exhaust = exhaust.plus(substance, -taken);
            result = result.plusSolute(substance, taken);
        }
        Solutions.Reacted reacted = Solutions.react(result, none, registry);
        return new Pass(reacted.solution(), exhaust, reacted.gas());
    }

    private Absorption() {}
}
