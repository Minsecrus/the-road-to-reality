package com.trtr.process;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 分馏（docs/038 煤焦油）：甑里混着几种油时，一锅蒸不净——沸点相近的一起过来。
 * 甑上砌精馏柱（每节 {@value #PLATES_PER_SECTION} 块理论板）并回流，馏分才切得开：
 * 柱子越高，分得开的沸点差越小，出料也越慢（回流把一部分馏出送回了柱里）。
 *
 * <p>对任何按 {@link Oils} 登记的油都成立，石油的馏分同样从这里走。水和溶在水里的气体
 * 不参与拖带（不模拟水蒸气蒸馏），表现与 {@link Distillation} 相同。
 *
 * <p>数字是为玩法选的：真实的分离度由全回流下的 Fenske 方程给出，这里简化成
 * smear ∝ 1/(板数+1)，裸甑 45 K——苯（353 K）和甲苯（384 K）差 31 K，一锅蒸出来还是混的；
 * 三节柱（7 块板）11 K，切得开。
 */
public final class Fractionation {
    /** 裸甑（1 块理论板）分不开的沸点差，K。 */
    public static final double POT_SMEAR_K = 45;
    /** 一节精馏柱折合的理论板数。 */
    public static final int PLATES_PER_SECTION = 2;
    /** 柱高最多数这么多节（更高的不再变好）。 */
    public static final int MAX_SECTIONS = 16;

    public record Step(Solution pot, Mixture vapour) {}

    /** 裸甑加 n 节柱的理论板数。 */
    public static int plates(int sections) {
        return 1 + PLATES_PER_SECTION * Math.max(0, Math.min(MAX_SECTIONS, sections));
    }

    /** 沸点差小于它的两种油在馏出里分不开（按差距的比例被拖带出来）。 */
    public static double smearK(int plates) {
        return POT_SMEAR_K * 2 / (Math.max(1, plates) + 1);
    }

    /** 回流吃掉的出料：板数越多回流越大，净出料按 2/(板数+1) 变慢。裸甑是 1，不变。 */
    public static double productFraction(int plates) {
        return 2.0 / (Math.max(1, plates) + 1);
    }

    /**
     * 一步（1 秒）。与 {@link Distillation#step} 同一约定：joules 是从火里得到的热，vessel 是甑自己的热容。
     * 回流把一部分馏出送回柱里再蒸一遍，所以柱子越高，蒸出同样多的油要的热越多。
     * 切点不是油、或锅里没有第二种油时与 Distillation 完全一致，只是也要付回流的热。
     */
    public static Step step(Solution pot, double joules, double vessel, int plates) {
        Mixture none = Mixture.empty(pot.temperatureK());
        if (pot.isEmpty()) {
            return new Step(pot, none);
        }
        double capacity = Solutions.heatCapacity(pot) + vessel;
        Optional<Substance> boiler = Distillation.lowestBoiler(pot);
        double cutBoil = boiler.isEmpty() ? Double.POSITIVE_INFINITY : Distillation.boilingPoint(boiler.get());
        double spare = joules + capacity * (pot.temperatureK() - cutBoil);
        if (boiler.isEmpty() || spare <= 0) {
            return new Step(pot.atTemperature(pot.temperatureK() + joules / capacity), none);
        }
        double product = spare * productFraction(plates); // the rest of the heat boils the reflux over again
        Substance cut = boiler.get();
        if (!Oils.isOil(cut)) {
            Distillation.Step plain = Distillation.step(pot.atTemperature(cutBoil), product, vessel);
            return new Step(plain.pot(), plain.vapour());
        }
        // 切点温度下一起过来的油：沸点差 dt < smear 的按 1 - dt/smear 的强度拖带。
        double smear = smearK(plates);
        Map<Substance, Double> rates = new LinkedHashMap<>();
        for (Map.Entry<Substance, Double> entry : pot.solutes().asMap().entrySet()) {
            Substance solute = entry.getKey();
            double boil = Distillation.boilingPoint(solute);
            if (!Oils.isOil(solute) || Double.isNaN(boil)) {
                continue;
            }
            double weight = 1 - (boil - cutBoil) / smear;
            if (weight <= 0) {
                continue;
            }
            double rate = weight * entry.getValue();
            rates.put(solute, rate);
        }
        double needed = 0;
        for (Map.Entry<Substance, Double> entry : rates.entrySet()) needed += entry.getValue() * Distillation.vaporisationJoules(entry.getKey());
        double scale = needed <= 0 ? 0 : Math.min(1, product / needed);
        Mixture vapour = Mixture.empty(cutBoil);
        Solution rest = pot.atTemperature(cutBoil + Math.max(0, product - needed) / capacity);
        for (Map.Entry<Substance, Double> entry : rates.entrySet()) {
            double moles = Math.min(entry.getValue() * scale, pot.solutes().amountOf(entry.getKey()));
            if (moles > 0) {
                vapour = vapour.plus(entry.getKey(), moles);
                rest = rest.plusSolute(entry.getKey(), -moles);
            }
        }
        return new Step(rest, vapour);
    }

    private Fractionation() {}
}
