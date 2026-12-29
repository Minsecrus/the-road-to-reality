package com.trtr.process;

import static com.trtr.chem.TRTRSubstances.*;

import java.util.Map;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;

/**
 * 洗涤塔（docs/014：CO2 用水或碱液洗去；氨氧化后的吸收）。一批气体穿过塔里的洗液：
 * <ul>
 * <li>可溶气体（NH3、HCl、SO2、HF）溶到饱和为止；液里有能与它反应的东西（酸吸氨）就边溶边反应。</li>
 * <li>CO2：碱液按 2NaOH + CO2 化学吸收；清水只能按常压溶解度带走一点（每升 0.039 mol），所以水洗要不停换水。</li>
 * <li>NO2、SO3 遇水成酸，不看饱和；NO2 成酸放出的 NO 被气流里剩余的氧再氧化，回头再吸收。</li>
 * </ul>
 * 一次穿塔吸收可吸收量的 90%。
 */
public final class Scrubbing {
    public static final double EFFICIENCY = 0.90;
    /** 常压、常温下 CO2 在水里的溶解度 mol/L。 */
    public static final double CO2_MOL_PER_LITRE = 0.039;
    private static final int ROUNDS = 12;
    private static final double EPS = 1e-9;

    public record Pass(Solution liquid, Mixture exhaust) {}

    private static boolean reactive(Substance gas) {
        return gas.equals(FluidSubstances.SULFUR_TRIOXIDE) || gas.equals(SynthesisSubstances.NITROGEN_DIOXIDE);
    }

    private static double room(Substance gas, Solution liquid) {
        if (reactive(gas)) {
            return liquid.waterMb() / Solution.WATER_MOLAR_MASS;
        }
        if (gas.equals(CARBON_DIOXIDE)) {
            double chemical = (liquid.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE)) / 2;
            double physical = CO2_MOL_PER_LITRE * liquid.waterMb() / 1000.0 - liquid.solutes().amountOf(CARBON_DIOXIDE);
            return Math.max(chemical, Math.max(0, physical));
        }
        if (Solubility.isSoluble(gas) && gas.phaseAt(Solubility.COLD_K) == Substance.Phase.GAS) {
            return Math.max(0, Solubility.maxMoles(gas, liquid.waterMb(), liquid.temperatureK()) - liquid.solutes().amountOf(gas));
        }
        return 0;
    }

    /** 一批气体穿过洗液。没有水就什么也不吸收。 */
    public static Pass pass(Mixture gas, Solution liquid, ReactionRegistry registry) {
        if (liquid.waterMb() <= 0 || gas.isEmpty()) {
            return new Pass(liquid, gas);
        }
        Mixture none = Mixture.empty(liquid.temperatureK());
        Mixture exhaust = gas;
        Solution result = liquid;
        // what may still be taken from each component on this pass
        Mixture budget = gas.scaled(EFFICIENCY);
        for (int round = 0; round < ROUNDS; round++) {
            boolean progressed = false;
            for (Map.Entry<Substance, Double> entry : budget.asMap().entrySet()) {
                Substance substance = entry.getKey();
                double taken = Math.min(Math.min(entry.getValue(), exhaust.amountOf(substance)), room(substance, result));
                if (taken <= EPS) {
                    continue;
                }
                exhaust = exhaust.plus(substance, -taken);
                budget = budget.plus(substance, -taken);
                result = result.plusSolute(substance, taken);
                progressed = true;
            }
            if (!progressed) {
                break;
            }
            // dissolved CO2 that is merely physically held must not be driven off by the solver
            double heldCo2 = result.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE) > EPS ? 0
                    : result.solutes().amountOf(CARBON_DIOXIDE);
            Solutions.Reacted reacted = Solutions.react(result.plusSolute(CARBON_DIOXIDE, -heldCo2), none, registry);
            result = reacted.solution().plusSolute(CARBON_DIOXIDE, heldCo2);
            Mixture escaped = reacted.gas();
            // NO given off by 3NO2 + H2O → 2HNO3 + NO meets the spare oxygen and goes round again
            double nitricOxide = escaped.amountOf(SynthesisSubstances.NITRIC_OXIDE);
            double reoxidised = Math.min(nitricOxide, 2 * exhaust.amountOf(OXYGEN));
            if (reoxidised > EPS) {
                escaped = escaped.plus(SynthesisSubstances.NITRIC_OXIDE, -reoxidised);
                exhaust = exhaust.plus(OXYGEN, -reoxidised / 2).plus(SynthesisSubstances.NITROGEN_DIOXIDE, reoxidised);
                budget = budget.plus(SynthesisSubstances.NITROGEN_DIOXIDE, reoxidised * EFFICIENCY);
            }
            exhaust = exhaust.plusAll(escaped);
        }
        return new Pass(result, exhaust);
    }

    /** 洗涤塔默认的液相反应表。 */
    public static ReactionRegistry registry() {
        return SynthesisReactions.scrubber();
    }

    private Scrubbing() {}
}
