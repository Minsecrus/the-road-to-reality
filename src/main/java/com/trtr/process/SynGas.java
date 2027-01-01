package com.trtr.process;

import static com.trtr.chem.TRTRSubstances.*;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;

/**
 * 合成气（docs/014 合成氨的前三行）：水煤气发生炉的鼓风与制气、变换炉、反应器的热平衡。纯函数，一步一秒。
 * <p>发生炉：鼓风时焦炭烧成 CO2（床温 &lt; 1200 K）或 CO（≥ 1200 K）放热，出的是发生炉煤气（氮源）；
 * 停风通蒸汽时 C + H2O → CO + H2 吸热，床温掉到 1100 K 以下就不再出气，得再鼓风。
 */
public final class SynGas {
    public static final double OXYGEN_IN_AIR = 0.21;
    /** 通汽量：每秒蒸汽 mol。 */
    public static final double STEAM_MOL = 2;
    /** 点着的最低床温。 */
    public static final double IGNITION_K = 700;
    public static final double MAX_BED_K = 1900;
    /** 料床连炉衬的热容 kJ/K、向外散热 kJ/(K·s)。 */
    public static final double BED_KJ_PER_K = 60;
    /** 煤气穿过上面的生焦、绕过汽套才出炉，它的热有七成留在炉里（烘焦、烧汽），其余带走。 */
    public static final double GAS_HEAT_KEPT = 0.7;
    public static final double BED_LOSS = 0.05;
    /** 反应焓 kJ/mol：C→CO2、C→CO、S→SO2 放热，水煤气吸热，变换放热。 */
    public static final double H_CO2 = 394;
    public static final double H_CO = 110.5;
    public static final double H_SO2 = 297;
    public static final double H_WATER_GAS = 131;
    public static final double H_SHIFT = 41;
    /** 变换用的水是液态加进去的，先要汽化：每 mol 吸 44 kJ，与变换的放热大致相抵。 */
    public static final double H_VAPORISATION = 44;
    /** 变换炉每秒最多变换的 CO mol（活性 100% 时）。 */
    public static final double SHIFT_MOL = 5;
    /** Fe3O4 催化剂：每通过 1 mol 硫活性 −1%（017：S 中毒慢）。 */
    public static final double SHIFT_SULFUR_POISON = 0.01;
    /** 反应器（变换炉、合成塔）的热容、底火传热、散热。篝火 900 K 垫底时空载平衡在约 700 K。 */
    public static final double REACTOR_KJ_PER_K = 20;
    public static final double REACTOR_FIRE = 0.2;
    public static final double REACTOR_LOSS = 0.1;

    /** 发生炉一步的结果。 */
    public record Producer(double carbonMol, double sulfurMol, double waterMol, double temperatureK, Mixture gas) {}

    /** 出炉的煤气带走多少热，kJ。 */
    private static double carried(Mixture gas, double temperatureK, double ambientK) {
        return Combustion.gasJoulesPerK(gas) / 1000 * (1 - GAS_HEAT_KEPT) * Math.max(0, temperatureK - ambientK);
    }

    /** 不鼓风也不通汽：只散热。 */
    public static double idle(double temperatureK, double ambientK) {
        return Math.min(MAX_BED_K, temperatureK - BED_LOSS * (temperatureK - ambientK) / BED_KJ_PER_K);
    }

    /** 鼓进 airMol 的空气。床温不到 700 K（没点着）时空气原样穿过。焦炭里的硫按比例烧成 SO2。 */
    public static Producer blow(double carbonMol, double sulfurMol, double waterMol, double temperatureK, double airMol,
            double ambientK) {
        double oxygen = airMol * OXYGEN_IN_AIR;
        double nitrogen = airMol - oxygen;
        Mixture gas = Mixture.of(Heat.AMBIENT_K, FluidSubstances.NITROGEN, nitrogen);
        if (temperatureK < IGNITION_K || carbonMol <= 0) {
            Mixture through = gas.plus(OXYGEN, oxygen);
            return new Producer(carbonMol, sulfurMol, waterMol, idle(temperatureK, ambientK) - carried(through, temperatureK, ambientK) / BED_KJ_PER_K, through);
        }
        boolean toMonoxide = temperatureK >= SynthesisReactions.CO_FORMATION.condition().minTempK();
        double carbonPerOxygen = toMonoxide ? 2 : 1;
        double sulfurBurned = Math.min(sulfurMol, Math.min(oxygen, oxygen * carbonPerOxygen * sulfurMol / carbonMol));
        double carbonBurned = Math.min(carbonMol, (oxygen - sulfurBurned) * carbonPerOxygen);
        double oxygenLeft = oxygen - sulfurBurned - carbonBurned / carbonPerOxygen;
        double heat = sulfurBurned * H_SO2 + carbonBurned * (toMonoxide ? H_CO : H_CO2);
        gas = gas.plus(toMonoxide ? CARBON_MONOXIDE : CARBON_DIOXIDE, carbonBurned).plus(SULFUR_DIOXIDE, sulfurBurned)
                .plus(OXYGEN, oxygenLeft);
        double next = temperatureK + (heat - carried(gas, temperatureK, ambientK) - BED_LOSS * (temperatureK - ambientK)) / BED_KJ_PER_K;
        return new Producer(carbonMol - carbonBurned, sulfurMol - sulfurBurned, waterMol, Math.min(MAX_BED_K, next), gas);
    }

    /** 通一秒蒸汽。床温不到 1100 K 不出气，水也不耗。 */
    public static Producer steam(double carbonMol, double sulfurMol, double waterMol, double temperatureK, double ambientK) {
        if (temperatureK < SynthesisReactions.WATER_GAS_K || carbonMol <= 0 || waterMol <= 0) {
            return new Producer(carbonMol, sulfurMol, waterMol, idle(temperatureK, ambientK), Mixture.empty(Heat.AMBIENT_K));
        }
        double made = Math.min(STEAM_MOL, Math.min(carbonMol, waterMol));
        Mixture gas = Mixture.of(Heat.AMBIENT_K, CARBON_MONOXIDE, made).plus(HYDROGEN, made);
        if (made > 1e-9) com.trtr.chem.ReactionLog.record(SynthesisReactions.WATER_GAS);
        double next = temperatureK - (made * H_WATER_GAS + carried(gas, temperatureK, ambientK) + BED_LOSS * (temperatureK - ambientK)) / BED_KJ_PER_K;
        return new Producer(carbonMol - made, sulfurMol, waterMol - made, Math.min(MAX_BED_K, next), gas);
    }

    /** 变换炉一步的结果。 */
    public record Shift(Mixture gas, double waterMol, double converted, double activity, double heatKJ) {}

    /** 温度在不在变换的窗口里。 */
    public static boolean shiftWindow(double temperatureK) {
        return temperatureK >= SynthesisReactions.SHIFT_MIN_K && temperatureK <= SynthesisReactions.SHIFT_MAX_K;
    }

    /**
     * 一批气体过变换炉：窗口内每秒至多 5 mol × 活性的 CO 与炉里的水变成 CO2 + H2。
     * 气体里的硫（SO2）使催化剂每 mol −1%。
     */
    public static Shift shift(Mixture gas, double waterMol, double temperatureK, double activity) {
        double sulfur = gas.amountOf(SULFUR_DIOXIDE);
        double after = Math.max(0, activity - SHIFT_SULFUR_POISON * sulfur);
        if (!shiftWindow(temperatureK) || activity <= 0) {
            return new Shift(gas, waterMol, 0, after, 0);
        }
        double converted = Math.max(0, Math.min(gas.amountOf(CARBON_MONOXIDE), Math.min(waterMol, SHIFT_MOL * activity)));
        Mixture out = gas.plus(CARBON_MONOXIDE, -converted).plus(CARBON_DIOXIDE, converted).plus(HYDROGEN, converted);
        if (converted > 1e-9) com.trtr.chem.ReactionLog.record(SynthesisReactions.WATER_GAS_SHIFT);
        return new Shift(out, waterMol - converted, converted, after, converted * (H_SHIFT - H_VAPORISATION));
    }

    /**
     * 反应器的温度走一步：底火（没有为 null）传热，从那团火里扣；反应放热、向外散热。
     */
    public static double reactorStep(double temperatureK, Flame flame, double reactionKJ, double ambientK) {
        double fire = flame == null ? 0 : flame.give(Math.max(0, REACTOR_FIRE * 1000 * (flame.kelvin() - temperatureK))) / 1000;
        return temperatureK + (fire + reactionKJ - REACTOR_LOSS * (temperatureK - ambientK)) / REACTOR_KJ_PER_K;
    }

    /** 氢与氮之比；没有氮返回正无穷。合成氨要 3。 */
    public static double hydrogenToNitrogen(Mixture gas) {
        double nitrogen = gas.amountOf(FluidSubstances.NITROGEN);
        return nitrogen <= 0 ? Double.POSITIVE_INFINITY : gas.amountOf(HYDROGEN) / nitrogen;
    }

    /** 气体里的水汽出设备就冷凝掉。 */
    public static Mixture dried(Mixture gas) {
        return gas.filter(substance -> !substance.equals(WATER));
    }

    static {
        SynthesisSubstances.all();
    }

    private SynGas() {}
}
