package com.trtr.process;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 蒸馏（docs/018「溶液」甑 + 冷凝器）：按沸点由低到高分出挥发成分。
 * 甑里的液体升温到最低的那个沸点就停在那里，直到这种成分蒸完，再继续升温。
 * 溶在水里的气体（HCl、NH3）加热到 330 K 被赶出来。固体溶质不挥发，留在甑底。
 */
public final class Distillation {
    /** 溶解的气体被赶出溶液的温度。 */
    public static final double DEGAS_K = 330;

    /** vapour 里的水以 mol 计（物质 water）。 */
    public record Step(Solution pot, Mixture vapour) {}

    /** 溶液里某成分开始蒸出的温度；不挥发返回 NaN。 */
    public static double boilingPoint(Substance substance) {
        return Double.isNaN(substance.boilK()) ? Double.NaN : Math.max(DEGAS_K, substance.boilK());
    }

    /** 下一个蒸出的成分：沸点最低的挥发性溶质，或轮到它时的水；都没有返回空（Fractionation 也用）。 */
    static Optional<Substance> lowestBoiler(Solution pot) {
        Optional<Substance> solute = pot.solutes().components().stream()
                .filter(substance -> !Double.isNaN(boilingPoint(substance)))
                .min(Comparator.comparingDouble(Distillation::boilingPoint));
        if (pot.waterMb() > 0 && (solute.isEmpty() || boilingPoint(solute.get()) > boilingPoint(TRTRSubstances.WATER))) {
            return Optional.of(TRTRSubstances.WATER);
        }
        return solute;
    }

    /**
     * 一步（1 秒）。sourceK 是甑下火的温度；maxMoles 是这一步最多蒸出多少 mol。
     * 火温不到最低沸点时只升温，不出气。
     */
    public static Step step(Solution pot, double sourceK, double maxMoles) {
        Mixture none = Mixture.empty(pot.temperatureK());
        if (pot.isEmpty()) {
            return new Step(pot, none);
        }
        double next = Heat.step(pot.temperatureK(), sourceK);
        Optional<Substance> boiler = lowestBoiler(pot);
        if (boiler.isEmpty() || next < boilingPoint(boiler.get())) {
            return new Step(pot.atTemperature(next), none);
        }
        Substance substance = boiler.get();
        double boil = boilingPoint(substance);
        if (substance.equals(TRTRSubstances.WATER)) {
            double moles = Math.min(maxMoles, pot.waterMb() / Solution.WATER_MOLAR_MASS);
            Solution rest = pot.withWater(pot.waterMb() - moles * Solution.WATER_MOLAR_MASS).atTemperature(boil);
            return new Step(rest, Mixture.of(boil, substance, moles));
        }
        double moles = Math.min(maxMoles, pot.solutes().amountOf(substance));
        return new Step(pot.plusSolute(substance, -moles).atTemperature(boil), Mixture.of(boil, substance, moles));
    }

    /** 蒸气在冷凝器里凝成的液体：水回到 mB，其余成为溶质。 */
    public static Solution condense(Mixture vapour, double temperatureK) {
        double water = vapour.amountOf(TRTRSubstances.WATER) * Solution.WATER_MOLAR_MASS;
        Mixture solutes = Mixture.empty(temperatureK);
        for (Map.Entry<Substance, Double> entry : vapour.asMap().entrySet()) {
            if (!entry.getKey().equals(TRTRSubstances.WATER)) {
                solutes = solutes.plus(entry.getKey(), entry.getValue());
            }
        }
        return Solution.of(water, solutes, temperatureK);
    }

    private Distillation() {}
}
