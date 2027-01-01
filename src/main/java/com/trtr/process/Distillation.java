package com.trtr.process;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;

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

    /** 每蒸出 1 mol 要多少焦耳。 */
    static double vaporisationJoules(Substance substance) {
        return Math.max(1, substance.vaporisationJoules());
    }

    /** 这股蒸气在冷凝器里凝成 toK 度的液体，放出多少热：汽化时付的那一份，加上凉下来的那一截。 */
    public static double condensingJoules(Mixture vapour, double toK) {
        double joules = vapour.heatCapacity() * Math.max(0, vapour.temperatureK() - toK);
        for (Map.Entry<Substance, Double> entry : vapour.asMap().entrySet()) {
            if (boilingPoint(entry.getKey()) > toK) joules += entry.getValue() * entry.getKey().vaporisationJoules();
        }
        return joules;
    }

    /**
     * 一步（1 秒）。joules 是这一秒从火里得到的热，vessel 是甑自己的热容 J/K。先把锅里热到最低的那个沸点，
     * 余下的热按汽化热算能蒸出多少；热不够就只升温，不出气。
     */
    public static Step step(Solution pot, double joules, double vessel) {
        Mixture none = Mixture.empty(pot.temperatureK());
        if (pot.isEmpty()) {
            return new Step(pot, none);
        }
        double capacity = Solutions.heatCapacity(pot) + vessel;
        Optional<Substance> boiler = lowestBoiler(pot);
        double boil = boiler.isEmpty() ? Double.POSITIVE_INFINITY : boilingPoint(boiler.get());
        double left = joules + capacity * (pot.temperatureK() - boil);
        if (boiler.isEmpty() || left <= 0) {
            return new Step(pot.atTemperature(pot.temperatureK() + joules / capacity), none);
        }
        Substance substance = boiler.get();
        boolean water = substance.equals(TRTRSubstances.WATER);
        double held = water ? pot.waterMb() / Solution.WATER_MOLAR_MASS : pot.solutes().amountOf(substance);
        double moles = Math.min(left / vaporisationJoules(substance), held);
        // What is left over once this one has boiled away goes on heating the pot.
        double after = boil + (left - moles * vaporisationJoules(substance)) / capacity;
        Solution rest = water ? pot.withWater(pot.waterMb() - moles * Solution.WATER_MOLAR_MASS) : pot.plusSolute(substance, -moles);
        return new Step(rest.atTemperature(after), Mixture.of(boil, substance, moles));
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
