package com.trtr.process;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 迪肯法制氯（docs/014、016 `deacon_chlorine`）：4HCl + O2 ⇌ 2Cl2 + 2H2O，氯化铜催化，650～750 K。
 *
 * <p>放热、分子数减少的可逆反应，转化率受平衡限制——016 的求解规则不做平衡计算，这里是例外，单独算：
 * ΔH = −114.4 kJ、ΔS = −128.8 J/K（每 4 mol HCl），K = exp(−ΔG/RT)，1 atm。
 *
 * <pre>
 * 床温 K    K       4HCl + 空气    4HCl + 纯氧    空气加倍
 * 650      292     77%            80%            82%
 * 700      64      71%            74%            76%
 * 750      17      65%            68%            70%
 * </pre>
 *
 * 所以出口气里总有三成上下的氯化氢没反应：水洗塔把它洗下来成盐酸回用，剩下的氯气去漂白粉室。
 * 低于 650 K 催化剂不起作用；高于 750 K 氯化铜挥发，催化剂每秒少 1%。
 */
public final class Deacon {
    public static final double MIN_K = 650;
    public static final double MAX_K = 750;
    /** 每 4 mol HCl 的反应焓，kJ（放热为负）。 */
    public static final double REACTION_ENTHALPY_KJ = -114.4;
    public static final double REACTION_ENTROPY_KJ_PER_K = -0.1288;
    public static final double GAS_CONSTANT_KJ = 8.314e-3;
    /** 空气里每 mol 氧带的氮。 */
    public static final double NITROGEN_PER_OXYGEN = 0.79 / 0.21;
    /** 床层每秒过的氯化氢，mol。 */
    public static final double MAX_HCL_PER_SECOND = 4;
    /** 装满一床催化剂的氯化铜，mol；不足按比例只有一部分气体碰得到催化剂。 */
    public static final double CATALYST_FULL_MOL = 1.0;
    public static final double CATALYST_CAPACITY_MOL = 2.0;
    /** 高于 750 K 时氯化铜每秒挥发掉的比例。 */
    public static final double VOLATILISATION_PER_SECOND = 0.01;
    /** 床层比下面的火冷这么多（隔着砖套）。篝火 900 K → 700 K，正在窗口中间；炉子 1100 K → 900 K，太热。 */
    public static final double FIRE_OFFSET_K = 200;
    public static final double BED_HEAT_CAPACITY_KJ = 40;
    public static final double BED_APPROACH_PER_SECOND = 0.05;

    /** 一次过床的结果：出口气体（含没反应的 HCl、O2、带进来的 N2、生成的 Cl2 和水汽），反应掉的 HCl。 */
    public record Pass(Mixture out, double convertedHcl) {
        public double chlorine() {
            return convertedHcl / 2;
        }
    }

    public static double equilibriumConstant(double temperatureK) {
        double gibbs = REACTION_ENTHALPY_KJ - temperatureK * REACTION_ENTROPY_KJ_PER_K;
        return Math.exp(-gibbs / (GAS_CONSTANT_KJ * temperatureK));
    }

    public static boolean inWindow(double temperatureK) {
        return temperatureK >= MIN_K && temperatureK <= MAX_K;
    }

    /** 这些氯化氢按计量要的氧里，进气没带够的那部分由空气补：返回要吸进来的空气（O2 + N2）。 */
    public static Mixture airFor(double hclMol, double oxygenMol) {
        double short_ = Math.max(0, hclMol / 4 - oxygenMol);
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.OXYGEN, short_).plus(FluidSubstances.NITROGEN, short_ * NITROGEN_PER_OXYGEN);
    }

    /** 这份气体在 temperatureK、1 atm 下到达平衡时的组成。反应进度用二分法解 Q(ξ) = K。 */
    public static Pass equilibrium(Mixture feed, double temperatureK) {
        double hcl = feed.amountOf(FluidSubstances.HYDROCHLORIC_ACID);
        double oxygen = feed.amountOf(TRTRSubstances.OXYGEN);
        double chlorine = feed.amountOf(FluidSubstances.CHLORINE);
        double steam = feed.amountOf(TRTRSubstances.WATER);
        double inert = feed.totalMoles() - hcl - oxygen - chlorine - steam;
        double limit = Math.min(hcl / 4, oxygen);
        if (limit <= 1e-12) {
            return new Pass(feed, 0);
        }
        double k = equilibriumConstant(temperatureK);
        double low = 0;
        double high = limit;
        for (int i = 0; i < 80; i++) {
            double extent = (low + high) / 2;
            double a = hcl - 4 * extent;
            double b = oxygen - extent;
            double c = chlorine + 2 * extent;
            double d = steam + 2 * extent;
            double total = a + b + c + d + inert;
            // Δn = −1: Q = (nCl2² nH2O²) / (nHCl⁴ nO2) × n_total at 1 atm.
            boolean short_ = a <= 0 || b <= 0 || c * c * d * d * total >= k * a * a * a * a * b;
            if (short_) high = extent;
            else low = extent;
        }
        double extent = low;
        Mixture out = feed.plus(FluidSubstances.HYDROCHLORIC_ACID, -4 * extent).plus(TRTRSubstances.OXYGEN, -extent)
                .plus(FluidSubstances.CHLORINE, 2 * extent).plus(TRTRSubstances.WATER, 2 * extent);
        return new Pass(out, 4 * extent);
    }

    /**
     * 一秒：进气过床。窗口以下或没有催化剂，气体原样穿过；催化剂不满一床时只有相应比例的气体到达平衡，其余旁通。
     * 高于窗口照样按那个温度的平衡转化（更低），催化剂另算挥发。
     */
    public static Pass step(Mixture feed, double temperatureK, double catalystMol) {
        double reach = Math.max(0, Math.min(1, catalystMol / CATALYST_FULL_MOL));
        if (temperatureK < MIN_K || reach <= 0 || feed.isEmpty()) {
            return new Pass(feed, 0);
        }
        Pass over = equilibrium(feed.scaled(reach), temperatureK);
        if (over.convertedHcl() > 1e-9) {
            com.trtr.chem.ReactionLog.record(com.trtr.chem.LateChemReactions.DEACON_CHLORINE); // 平衡计算绕过 solve：自报
        }
        return new Pass(reach >= 1 ? over.out() : over.out().plusAll(feed.scaled(1 - reach)), over.convertedHcl());
    }

    /**
     * 床层一秒后的温度：向（火温 − {@link #FIRE_OFFSET_K}）或环境温度靠近 5%，再加上反应热。升温的热从下面那团火里取，火给不出就热得慢；
     * fire 为 null 表示下面没有火。
     */
    public static double bedTemperature(double temperatureK, Flame fire, double convertedHcl, double ambientK) {
        double heat = convertedHcl / 4 * -REACTION_ENTHALPY_KJ;
        double target = fire == null ? ambientK : Math.max(ambientK, fire.kelvin() - FIRE_OFFSET_K);
        double next = temperatureK + (target - temperatureK) * BED_APPROACH_PER_SECOND;
        if (next > temperatureK && fire != null) next = fire.warm(temperatureK, next, BED_HEAT_CAPACITY_KJ * 1000, ambientK);
        return next + heat / BED_HEAT_CAPACITY_KJ;
    }

    /** 一秒后床里还剩的氯化铜。 */
    public static double catalystAfter(double catalystMol, double temperatureK) {
        return temperatureK > MAX_K ? catalystMol * (1 - VOLATILISATION_PER_SECOND) : catalystMol;
    }

    private Deacon() {}
}
