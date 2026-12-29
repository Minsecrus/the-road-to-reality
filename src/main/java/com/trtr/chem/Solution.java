package com.trtr.chem;

import java.util.Map;

/**
 * 溶液（docs/018「溶液」）：水量 mB + 溶质 mol + 悬浮的细固体 mol + 温度。不可变。
 * 浓度、密度、pH 都是视图。1 mB = 1 mL；水按 1 g/mL。
 * 悬浮物随液体一起流动（被泵走、被舀走），过滤或沉降才分得开；它不算浓度，但算体积和质量。
 */
public final class Solution {
    public static final double WATER_MOLAR_MASS = TRTRSubstances.WATER.molarMass();
    /** 浓硫酸与稀硫酸的分界：质量分数 78%（docs/017 耐蚀表）。 */
    public static final double CONCENTRATED_SULFURIC = 0.78;
    public static final Solution EMPTY = new Solution(0, Mixture.empty(Heat.AMBIENT_K), Mixture.empty(Heat.AMBIENT_K), Heat.AMBIENT_K);

    private final double waterMb;
    private final Mixture solutes;
    private final Mixture suspended;
    private final double temperatureK;

    private Solution(double waterMb, Mixture solutes, Mixture suspended, double temperatureK) {
        this.waterMb = waterMb < 1e-9 ? 0 : waterMb;
        this.solutes = solutes;
        this.suspended = suspended;
        this.temperatureK = temperatureK;
    }

    public static Solution of(double waterMb, Mixture solutes, Mixture suspended, double temperatureK) {
        return new Solution(waterMb, solutes.atTemperature(temperatureK), suspended.atTemperature(temperatureK), temperatureK);
    }

    public static Solution of(double waterMb, Mixture solutes, double temperatureK) {
        return of(waterMb, solutes, Mixture.empty(temperatureK), temperatureK);
    }

    /** 清水，常温。 */
    public static Solution water(double waterMb) {
        return of(waterMb, Mixture.empty(Heat.AMBIENT_K), Heat.AMBIENT_K);
    }

    /** 常温下只含一种溶质的溶液。 */
    public static Solution of(double waterMb, Substance solute, double moles) {
        return of(waterMb, Mixture.of(Heat.AMBIENT_K, solute, moles), Heat.AMBIENT_K);
    }

    public double waterMb() {
        return waterMb;
    }

    public Mixture solutes() {
        return solutes;
    }

    public Mixture suspended() {
        return suspended;
    }

    public double temperatureK() {
        return temperatureK;
    }

    public boolean isEmpty() {
        return waterMb <= 0 && solutes.isEmpty() && suspended.isEmpty();
    }

    public Solution withWater(double waterMb) {
        return new Solution(Math.max(0, waterMb), solutes, suspended, temperatureK);
    }

    public Solution withSolutes(Mixture solutes) {
        return of(waterMb, solutes, suspended, temperatureK);
    }

    public Solution withSuspended(Mixture suspended) {
        return of(waterMb, solutes, suspended, temperatureK);
    }

    public Solution plusSolute(Substance substance, double moles) {
        return new Solution(waterMb, solutes.plus(substance, moles), suspended, temperatureK);
    }

    public Solution atTemperature(double temperatureK) {
        return of(waterMb, solutes, suspended, temperatureK);
    }

    /** 按比例取出一份（水、溶质、悬浮物同比例）。 */
    public Solution scaled(double factor) {
        if (factor <= 0) {
            return EMPTY.atTemperature(temperatureK);
        }
        return new Solution(waterMb * factor, solutes.scaled(factor), suspended.scaled(factor), temperatureK);
    }

    /** 取出体积为 mB 的一份；不足时取全部。 */
    public Solution portion(double milliBuckets) {
        double volume = volumeMb();
        return volume <= 0 ? this : scaled(Math.min(1, Math.max(0, milliBuckets) / volume));
    }

    /** 两份直接合并，不反应、不算热；温度按质量加权。反应和放热用 process.Solutions.mix。 */
    public Solution plus(Solution other) {
        double mine = massG();
        double theirs = other.massG();
        double temperature = mine + theirs <= 0 ? temperatureK
                : (temperatureK * mine + other.temperatureK * theirs) / (mine + theirs);
        return of(waterMb + other.waterMb, solutes.plusAll(other.solutes), suspended.plusAll(other.suspended), temperature);
    }

    private static double volumeOf(Mixture mixture) {
        double volume = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            double density = entry.getKey().density();
            if (!Double.isNaN(density) && density > 0) {
                volume += entry.getKey().molarMass() * entry.getValue() / density;
            }
        }
        return volume;
    }

    /** 体积 mB：水 + 各溶质和悬浮物按自身密度折算的体积（理想混合；溶进去的气体不占体积）。 */
    public double volumeMb() {
        return waterMb + volumeOf(solutes) + volumeOf(suspended);
    }

    /** 质量 g。 */
    public double massG() {
        return waterMb + solutes.totalMass() + suspended.totalMass();
    }

    /** 清液（不含悬浮物）的密度 g/mL；空溶液按水计。 */
    public double density() {
        double volume = waterMb + volumeOf(solutes);
        return volume <= 0 ? 1.0 : (waterMb + solutes.totalMass()) / volume;
    }

    /** 浓度 mol/L（按清液体积）。 */
    public double concentration(Substance solute) {
        double volume = waterMb + volumeOf(solutes);
        return volume <= 0 ? 0 : solutes.amountOf(solute) / (volume / 1000.0);
    }

    /** 溶质在清液里的质量分数 0～1。 */
    public double massFraction(Substance solute) {
        double mass = waterMb + solutes.totalMass();
        return mass <= 0 ? 0 : solute.molarMass() * solutes.amountOf(solute) / mass;
    }

    /** 浓硫酸：H2SO4 质量分数 ≥ 78%。 */
    public boolean isConcentratedSulfuric() {
        return massFraction(FluidSubstances.SULFURIC_ACID) >= CONCENTRATED_SULFURIC - 1e-9;
    }

    /** 强酸给出的 H⁺ 减去强碱给出的 OH⁻，mol。弱酸弱碱（碳酸盐、氨）忽略。 */
    public double acidEquivalents() {
        return 2 * solutes.amountOf(FluidSubstances.SULFURIC_ACID)
                + solutes.amountOf(FluidSubstances.HYDROCHLORIC_ACID)
                + solutes.amountOf(FluidSubstances.NITRIC_ACID)
                - solutes.amountOf(FluidSubstances.SODIUM_HYDROXIDE)
                - solutes.amountOf(FluidSubstances.POTASSIUM_HYDROXIDE)
                - 2 * solutes.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE);
    }

    /** pH：强酸强碱按完全电离，结果限制在 0～14；没有水时按中性。 */
    public double pH() {
        double litres = (waterMb + volumeOf(solutes)) / 1000.0;
        if (waterMb <= 0 || litres <= 0) {
            return 7;
        }
        double net = acidEquivalents() / litres;
        if (Math.abs(net) < 1e-7) {
            return 7;
        }
        double value = net > 0 ? -Math.log10(net) : 14 + Math.log10(-net);
        return Math.max(0, Math.min(14, value));
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Solution solution && Math.abs(solution.waterMb - waterMb) < 1e-9
                && Math.abs(solution.temperatureK - temperatureK) < 1e-9
                && solution.solutes.asMap().equals(solutes.asMap())
                && solution.suspended.asMap().equals(suspended.asMap());
    }

    @Override
    public int hashCode() {
        return solutes.asMap().hashCode() * 31 + suspended.asMap().hashCode();
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, "%.1f mB %s susp %s @ %.0f K", waterMb, solutes.asMap(), suspended.asMap(), temperatureK);
    }
}
