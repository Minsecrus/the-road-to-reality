package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;

/**
 * 拜耳法与回转窑（docs/014 铝）。纯函数。
 * 溶出器是钢制压力容器：碱液可以热到 420 K 以上而不沸腾，铝土矿里的氢氧化铝溶成铝酸钠，
 * 铁、硅、黏土不溶，成赤泥（悬浮物）。降温加晶种的析出发生在普通容器里（FluidReactions.AQUEOUS 里的
 * bayer_precipitation），碱液留在母液里循环。回转窑 1300 K 把氢氧化铝烧成氧化铝。
 */
public final class Bayer {
    /** 溶出器的工作温度上限（约 5 atm 的饱和蒸汽）。 */
    public static final double DIGESTER_MAX_K = 430;
    /** 回转窑：驱动功率、燃料功率、热容、散热、每秒煅烧量。 */
    public static final double KILN_WATTS = 1000;
    /** 一格大小的窑头，烧得和一格炉排一样旺。 */
    public static final double KILN_FUEL_KW = 120;
    /** 料从冷端进来，烟气先把它烘热，出窑时只剩一半的热。 */
    public static final double KILN_GAS_HEAT_KEPT = 0.5;
    /** 手烧的炉子都多送三成风。 */
    public static final double KILN_EXCESS_AIR = 1.3;
    /** 一块木炭或焦炭 3.9 MJ（014 计量）。 */
    public static final double FUEL_PIECE_KJ = 3900;
    public static final double KILN_KJ_PER_K = 4;
    public static final double KILN_LOSS = 0.02;
    public static final double KILN_MOL_PER_SECOND = 1;

    public record Digestion(Solution liquor, Mixture solids, boolean occurred) {}

    /** 溶出：温度到 420 K 才反应；不溶的留成赤泥悬浮在液里，没溶完的氢氧化铝留在固体里。 */
    public static Digestion digest(Solution liquor, Mixture solids) {
        if (liquor.waterMb() <= 0 || liquor.temperatureK() < SynthesisReactions.DIGESTION_K) {
            return new Digestion(liquor, solids, false);
        }
        Solutions.Separation dissolved = Solutions.dissolve(liquor, solids);
        Solutions.Reacted reacted = Solutions.react(dissolved.solution(), dissolved.solids(), SynthesisReactions.DIGESTER);
        if (!reacted.occurred()) {
            return new Digestion(dissolved.solution(), dissolved.solids(), false);
        }
        // the pressure vessel keeps its temperature; red mud is stirred up into the liquor
        Mixture mud = reacted.sediment().filter(substance -> !substance.equals(SynthesisSubstances.GIBBSITE));
        Mixture rest = reacted.sediment().filter(substance -> substance.equals(SynthesisSubstances.GIBBSITE));
        Solution out = reacted.solution().withSuspended(reacted.solution().suspended().plusAll(mud))
                .atTemperature(liquor.temperatureK());
        return new Digestion(out, rest, true);
    }

    /** 赤泥：溶出后液里的悬浮物。 */
    public static Mixture redMud(Solution liquor) {
        return liquor.suspended();
    }

    /** 回转窑温度走一步：转着并烧着才升温。 */
    public static double kilnStep(double temperatureK, double ratio, boolean burning, double ambientK) {
        double heat = burning ? KILN_FUEL_KW * Math.max(0, Math.min(1, ratio)) : 0, carbon = heat * 1000 / Combustion.joules(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.TRTRSubstances.CARBON, 1));
        double smoke = Combustion.gasJoulesPerK(Combustion.flueGas(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.TRTRSubstances.CARBON, carbon), carbon / Combustion.OXYGEN_IN_AIR * KILN_EXCESS_AIR, 0)) / 1000;
        return temperatureK + (heat - (KILN_LOSS + smoke * (1 - KILN_GAS_HEAT_KEPT)) * (temperatureK - ambientK)) / KILN_KJ_PER_K;
    }

    /** temperatureK 是煅烧吃掉热以后的窑温。 */
    public record Calcination(Mixture charge, Mixture product, double temperatureK) {}

    /** 一份氢氧化铝从常温烘热、脱水，一共要吸多少热，kJ/mol（合每吨氧化铝四 GJ 上下，和真窑差不多）。 */
    private static final double CALCINE_KJ = SynthesisReactions.ALUMINA_CALCINATION.absorbsJoules() / 2000
            + SynthesisSubstances.GIBBSITE.heatCapacity(Heat.AMBIENT_K) * (SynthesisReactions.CALCINATION_K - Heat.AMBIENT_K) / 1000;

    /** 一秒的煅烧：≥ 1300 K 时氢氧化铝变成氧化铝，水汽散失。转得快，料走得快，可是热只够多少就烧多少。 */
    public static Calcination calcine(Mixture charge, double temperatureK, double ratio) {
        double available = charge.amountOf(SynthesisSubstances.GIBBSITE);
        if (temperatureK < SynthesisReactions.CALCINATION_K || available <= 0 || ratio <= 0) {
            return new Calcination(charge, Mixture.empty(Heat.AMBIENT_K), temperatureK);
        }
        double burned = Math.min(Math.min(available, KILN_MOL_PER_SECOND * Math.min(1, ratio)), (temperatureK - SynthesisReactions.CALCINATION_K) * KILN_KJ_PER_K / CALCINE_KJ);
        if (available - burned < 1e-4) burned = available; // the last crumbs go with the rest
        if (burned <= 1e-9 || temperatureK <= SynthesisReactions.CALCINATION_K) return new Calcination(charge, Mixture.empty(Heat.AMBIENT_K), temperatureK);
        com.trtr.chem.ReactionLog.record(SynthesisReactions.ALUMINA_CALCINATION);
        return new Calcination(charge.plus(SynthesisSubstances.GIBBSITE, -burned),
                Mixture.of(Heat.AMBIENT_K, SynthesisSubstances.ALUMINA, burned / 2), temperatureK - burned * CALCINE_KJ / KILN_KJ_PER_K);
    }

    private Bayer() {}
}
