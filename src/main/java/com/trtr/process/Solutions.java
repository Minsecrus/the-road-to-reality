package com.trtr.process;

import java.util.Map;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 溶液的单元操作（docs/018「溶液」）：溶解、析出、蒸发、降温结晶、汇流与反应、重结晶。
 * 全部是纯函数：溶液进，溶液和分出来的固体、气体出。
 */
public final class Solutions {
    /** 溶液比热 J/(g·K)，一律按水计。 */
    public static final double SPECIFIC_HEAT = WaterScale.HEAT_J_PER_MB_K;
    /** 纯硫酸稀释到无限稀放出的热 J/mol；按质量分数的下降线性折算。 */
    public static final double DILUTION_HEAT = 74_000;
    /** 强酸强碱中和，每 mol H⁺ 放热 J。 */
    public static final double NEUTRALISATION_HEAT = 57_000;
    public static final double BOILING_K = 373;
    /** 重结晶：每次留下 85% 的产品，带下 20% 的可溶杂质（docs/018）。 */
    public static final double RECRYSTALLISATION_YIELD = 0.85;
    public static final double RECRYSTALLISATION_CARRYOVER = 0.20;

    /** 分出固体的结果。 */
    public record Separation(Solution solution, Mixture solids) {}

    public record Evaporation(Solution solution, Mixture crystals, double evaporatedMb) {}

    /** 反应后的状态：溶液（新生成的细固体在悬浮物里）、沉底的固体、逸出的气体、放热 J。 */
    public record Reacted(Solution solution, Mixture sediment, Mixture gas, double heatJ, boolean occurred) {}

    /** 汇流结果。spatter：往浓硫酸里加了水，喷溅。 */
    public record Mixed(Solution solution, Mixture gas, double heatJ, boolean spatter) {}

    public record Recrystallisation(Mixture crystals, Solution motherLiquor, Mixture residue) {}

    private static final double EPS = 1e-9;

    /** 固体投入溶液：可溶物溶到饱和为止，其余和不溶物作为残渣返回。水合物溶解时放出结晶水。 */
    public static Separation dissolve(Solution solution, Mixture solids) {
        if (solids.isEmpty() || solution.waterMb() <= 0) {
            return new Separation(solution, solids);
        }
        double water = solution.waterMb();
        Mixture solutes = solution.solutes();
        Mixture residue = solids;
        for (Map.Entry<Substance, Double> entry : solids.asMap().entrySet()) {
            Substance solid = entry.getKey();
            Solubility.Hydrate hydrate = Solubility.hydrateOfCrystal(solid);
            Substance dissolved = hydrate == null ? solid : hydrate.dissolved();
            if (!Solubility.isSoluble(dissolved)) {
                continue;
            }
            double room = Solubility.maxMoles(dissolved, water, solution.temperatureK()) - solutes.amountOf(dissolved);
            double taken = Math.min(entry.getValue(), room);
            if (taken <= EPS) {
                continue;
            }
            solutes = solutes.plus(dissolved, taken);
            residue = residue.plus(solid, -taken);
            if (hydrate != null) {
                water += taken * hydrate.waters() * Solution.WATER_MOLAR_MASS;
            }
        }
        return new Separation(solution.withWater(water).withSolutes(solutes), residue);
    }

    /** 超过饱和的溶质全部析出（按晶体形态，水合物带走结晶水）。 */
    public static Separation precipitate(Solution solution) {
        return crop(solution, 1.0, 0.0, false);
    }

    /**
     * 析出一茬晶体。每种过饱和溶质析出 min(过饱和量, cropCap × 现有量)；
     * 没有过饱和的固体溶质被晶体夹带 entrainment × 现有量 × (析出比例 ÷ cropCap)。
     */
    private static Separation crop(Solution solution, double cropCap, double entrainment, boolean keepDeliquescent) {
        double water = solution.waterMb();
        double temperature = solution.temperatureK();
        Mixture solutes = solution.solutes();
        Mixture crystals = Mixture.empty(temperature);
        double fraction = 0;
        for (Map.Entry<Substance, Double> entry : solution.solutes().asMap().entrySet()) {
            Substance solute = entry.getKey();
            double excess = entry.getValue() - Solubility.maxMoles(solute, solution.waterMb(), temperature);
            if (excess <= EPS || (keepDeliquescent && Solubility.isDeliquescent(solute))
                    || solute.phaseAt(temperature) == Substance.Phase.GAS) {
                // 溶解的气体（HCl、NH3、Cl2）不结晶：过饱和的部分留在液里，由加热赶出。
                continue;
            }
            if (Oils.isOil(solute) && solute.phaseAt(temperature) == Substance.Phase.LIQUID) {
                // 液态的油是一层，不是晶体（chem.Oils）；冻到凝固点以下才析出（萘、蜡、沥青照常沉底）。
                continue;
            }
            double amount = Math.min(excess, cropCap * entry.getValue());
            fraction = Math.max(fraction, amount / entry.getValue());
            solutes = solutes.plus(solute, -amount);
            Solubility.Hydrate hydrate = Solubility.hydrateOfDissolved(solute);
            if (hydrate != null && water >= amount * hydrate.waters() * Solution.WATER_MOLAR_MASS) {
                water -= amount * hydrate.waters() * Solution.WATER_MOLAR_MASS;
                crystals = crystals.plus(hydrate.crystal(), amount);
            } else {
                crystals = crystals.plus(solute, amount);
            }
        }
        if (fraction > 0 && entrainment > 0) {
            for (Map.Entry<Substance, Double> entry : solution.solutes().asMap().entrySet()) {
                Substance solute = entry.getKey();
                boolean cropped = entry.getValue() - Solubility.maxMoles(solute, solution.waterMb(), temperature) > EPS;
                if (cropped || solute.phaseAt(Solubility.COLD_K) != Substance.Phase.SOLID) {
                    continue;
                }
                double carried = Math.min(entry.getValue(), entrainment * entry.getValue() * fraction / cropCap);
                solutes = solutes.plus(solute, -carried);
                crystals = crystals.plus(solute, carried);
            }
        }
        return new Separation(solution.withWater(water).withSolutes(solutes), crystals);
    }

    /** 露天晒不干的水量：潮解性溶质（苦卤里的 MgCl2）各自保持溶解所需的水。 */
    public static double bitternFloorMb(Solution solution) {
        double floor = 0;
        for (Map.Entry<Substance, Double> entry : solution.solutes().asMap().entrySet()) {
            if (Solubility.isDeliquescent(entry.getKey())) {
                floor += Solubility.waterToDissolve(entry.getKey(), entry.getValue(), solution.temperatureK());
            }
        }
        return floor;
    }

    /**
     * 蒸掉至多 milliBuckets 的水，析出超过饱和的晶体（先饱和者先出，不夹带）。
     * toDryness 为假时（日晒）蒸到苦卤为止，潮解性的盐留在卤水里。
     */
    public static Evaporation evaporate(Solution solution, double milliBuckets, boolean toDryness) {
        double floor = toDryness ? 0 : Math.min(solution.waterMb(), bitternFloorMb(solution));
        double removed = Math.max(0, Math.min(milliBuckets, solution.waterMb() - floor));
        // In the open air the deliquescent salts never come down: they hold on to the last of the water.
        Separation result = crop(solution.withWater(solution.waterMb() - removed), 1.0, 0.0, !toDryness);
        return new Evaporation(result.solution(), result.solids(), removed);
    }

    /** 在结晶池里缓慢降温：析出的晶体只夹带 20% 的可溶杂质，母液留下 15% 的产品。 */
    public static Separation crystallise(Solution solution, double targetK) {
        return crop(solution.atTemperature(targetK), RECRYSTALLISATION_YIELD, RECRYSTALLISATION_CARRYOVER, false);
    }

    /** 在普通容器里降温：过饱和的全部析出，杂质按同样比例一起下来，得不到提纯。 */
    public static Separation chill(Solution solution, double targetK) {
        return crop(solution.atTemperature(targetK), 1.0, 1.0, false);
    }

    private static double protons(Mixture mixture) {
        return 2 * mixture.amountOf(FluidSubstances.SULFURIC_ACID) + mixture.amountOf(FluidSubstances.HYDROCHLORIC_ACID)
                + mixture.amountOf(FluidSubstances.NITRIC_ACID);
    }

    /** 水的汽化热，J/mB：蒸锅、甑、锅炉、水套都用这一个数。 */
    public static final double VAPORISATION_J_PER_MB = WaterScale.LATENT_J_PER_MB;

    /** 整份溶液升高 1 K 要多少焦耳：水按比热，溶着和浮着的料按各自的热容。 */
    public static double heatCapacity(Solution solution) {
        return solution.waterMb() * SPECIFIC_HEAT + solution.solutes().heatCapacity() + solution.suspended().heatCapacity();
    }

    /** 一缸溶液连着缸壁凉一秒：每热 1 K 散 lossWattsPerK 瓦，凉向 towardsK。返回一秒后的温度。 */
    public static double cooled(Solution solution, double lossWattsPerK, double towardsK) {
        double capacity = heatCapacity(solution) + com.trtr.heat.Fires.BODY_J_PER_K;
        return (capacity * solution.temperatureK() + lossWattsPerK * towardsK) / (capacity + lossWattsPerK);
    }

    /** 升温：热量按溶液质量折算，到沸点为止。 */
    public static Solution heated(Solution solution, double heatJ) {
        double mass = solution.massG();
        if (mass <= 0 || heatJ == 0) {
            return solution;
        }
        return solution.atTemperature(Math.min(BOILING_K, solution.temperatureK() + heatJ / (mass * SPECIFIC_HEAT)));
    }

    /**
     * 溶液连同容器里的固体一起求解到稳态。新生成的不溶物和过饱和析出物进悬浮物，
     * 原来沉底的固体没反应掉的仍留在底部，不溶的气体逸出。
     */
    public static Reacted react(Solution solution, Mixture sediment, ReactionRegistry registry) {
        double temperature = solution.temperatureK();
        Mixture all = solution.solutes().plusAll(solution.suspended()).plusAll(sediment)
                .plus(TRTRSubstances.WATER, solution.waterMb() / Solution.WATER_MOLAR_MASS).atTemperature(temperature);
        if (registry.tick(all).isEmpty()) {
            return new Reacted(solution, sediment, Mixture.empty(temperature), 0, false);
        }
        Mixture settled = registry.settle(all);
        double heat = Math.max(0, protons(all) - protons(settled)) * NEUTRALISATION_HEAT;
        double water = settled.amountOf(TRTRSubstances.WATER) * Solution.WATER_MOLAR_MASS;
        Mixture solutes = Mixture.empty(temperature);
        Mixture suspended = Mixture.empty(temperature);
        Mixture bottom = Mixture.empty(temperature);
        Mixture gas = Mixture.empty(temperature);
        for (Map.Entry<Substance, Double> entry : settled.asMap().entrySet()) {
            Substance substance = entry.getKey();
            double amount = entry.getValue();
            if (substance.equals(TRTRSubstances.WATER)) {
                continue;
            }
            // What was lying on the bottom and is still there stays there; this also keeps crystals
            // that sit under a saturated liquor from being counted as dissolved.
            double stays = Math.min(amount, sediment.amountOf(substance));
            bottom = bottom.plus(substance, stays);
            amount -= stays;
            if (amount <= EPS) {
                continue;
            }
            if (Solubility.isSoluble(substance)) {
                if (substance.phaseAt(temperature) == Substance.Phase.GAS) {
                    // 反应放出的可溶气体（HCl、Cl2、NH3）只溶到饱和，多出来的冒出液面。
                    double room = Solubility.maxMoles(substance, water, temperature) - solutes.amountOf(substance);
                    double dissolved = Math.max(0, Math.min(amount, room));
                    solutes = solutes.plus(substance, dissolved);
                    gas = gas.plus(substance, amount - dissolved);
                } else {
                    solutes = solutes.plus(substance, amount);
                }
            } else if (substance.phaseAt(temperature) == Substance.Phase.GAS) {
                gas = gas.plus(substance, amount);
            } else if (Oils.isOil(substance)) {
                solutes = solutes.plus(substance, amount); // 反应生出的油是一层（chem.Oils）；凝固的由下面的 precipitate 沉底
            } else {
                suspended = suspended.plus(substance, amount);
            }
        }
        Separation separated = precipitate(Solution.of(water, solutes, suspended, temperature));
        if (water <= EPS) {
            // 干锅：没有液体可悬浮，固体全都落底。
            bottom = bottom.plusAll(separated.solution().suspended()).plusAll(separated.solids());
            Solution dry = separated.solution().withSuspended(Mixture.empty(temperature));
            return new Reacted(heated(dry, heat), bottom, gas, heat, true);
        }
        Solution result = separated.solution().withSuspended(separated.solution().suspended().plusAll(separated.solids()));
        return new Reacted(heated(result, heat), bottom, gas, heat, true);
    }

    /** 硫酸稀释热：各股里的酸，质量分数每下降 1（纯酸到无限稀）放 74 kJ/mol。 */
    public static double dilutionHeat(Solution first, Solution second) {
        Substance acid = FluidSubstances.SULFURIC_ACID;
        double after = first.plus(second).massFraction(acid);
        double heat = first.solutes().amountOf(acid) * (first.massFraction(acid) - after)
                + second.solutes().amountOf(acid) * (second.massFraction(acid) - after);
        return Math.max(0, heat * DILUTION_HEAT);
    }

    /**
     * 把 added 倒进 into：合并、算稀释热、反应到稳态。
     * 往浓硫酸（≥ 78%）里加比它稀的液体会喷溅；反过来把酸倒进水里只是发热（docs/016 危险物）。
     */
    public static Mixed mix(Solution into, Solution added, ReactionRegistry registry) {
        if (into.isEmpty()) {
            return new Mixed(added, Mixture.empty(added.temperatureK()), 0, false);
        }
        if (added.isEmpty()) {
            return new Mixed(into, Mixture.empty(into.temperatureK()), 0, false);
        }
        boolean spatter = into.isConcentratedSulfuric() && !added.isConcentratedSulfuric() && added.waterMb() > 0;
        double dilution = dilutionHeat(into, added);
        Reacted reacted = react(heated(into.plus(added), dilution), Mixture.empty(into.temperatureK()), registry);
        return new Mixed(reacted.solution(), reacted.gas(), dilution + reacted.heatJ(), spatter);
    }

    /**
     * 一次重结晶：粗品用刚好够的沸水溶解，滤去不溶物，冷到常温在结晶池里析出。
     * 标准情形下晶体留下 85% 的产品和 20% 的可溶杂质。
     */
    public static Recrystallisation recrystallise(Mixture crude, Substance product) {
        double water = Solubility.waterToDissolve(product, crude.amountOf(product), Solubility.HOT_K);
        Separation dissolved = dissolve(Solution.water(water).atTemperature(Solubility.HOT_K), crude);
        Separation cooled = crystallise(dissolved.solution(), Solubility.COLD_K);
        return new Recrystallisation(cooled.solids(), cooled.solution(), dissolved.solids());
    }

    private Solutions() {}
}
