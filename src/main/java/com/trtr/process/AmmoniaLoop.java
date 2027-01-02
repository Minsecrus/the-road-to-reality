package com.trtr.process;

import static com.trtr.chem.TRTRSubstances.*;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.GasMixture;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;

/**
 * 合成氨回路（docs/014 合成氨；docs/017 催化剂）：压缩机、合成塔、氨冷器、氢脆。纯函数，一步一秒。
 * <ul>
 * <li>压缩机 15 kW，把常压气体打进回路，每 mol 20 kJ，满功率每秒 0.75 mol，到 200 atm 为止。</li>
 * <li>合成塔：650～800 K、≥ 150 atm、铁触媒。气体每秒过一次床，单程把氨的摩尔分数做到 15% 为止；
 * 没有氨冷器把氨分出去，回路里的氨到 15% 就不再反应。</li>
 * <li>触媒：每通过 1 mol 硫永久 −10%；回路里的 CO 是暂时中毒，到 2% 时活性为零，放空后恢复。</li>
 * <li>氢脆：普通碳钢壳体在 ≥ 100 atm 的氢分压、≥ 500 K 下累计 20 分钟后爆裂；衬软铁或含铬钢不受影响。</li>
 * </ul>
 */
public final class AmmoniaLoop {
    public static final double COMPRESSOR_WATTS = 15_000;
    public static final double COMPRESSION_KJ_PER_MOL = 20;
    public static final double MAX_ATM = 200;
    /** 触媒床之外的自由容积，格。 */
    public static final double LOOP_VOLUME_BLOCKS = 0.05;
    public static final double SINGLE_PASS = 0.15;
    public static final double H_AMMONIA = 46;
    /** 氨的冷凝热，J/mol。 */
    public static final double CONDENSATION_J_PER_MOL = 23_300;
    /** 冷却水热过这个温度就凉不下回路里的氨。 */
    public static final double COOLANT_MAX_K = 313;
    public static final double SULFUR_POISON = 0.10;
    public static final double CO_DEAD_FRACTION = 0.02;
    public static final double ATTACK_ATM = 100;
    public static final double ATTACK_K = 500;
    public static final int SHELL_LIFE_SECONDS = 1200;
    /** 爆裂的威力（原版爆炸半径）。 */
    public static final float BURST_POWER = 4.0F;

    /** 壳体。 */
    public enum Shell {
        /** 普通碳钢单层壳：氢脆。 */
        CARBON_STEEL,
        /** 内衬软铁、外筒承压。 */
        LINED,
        /** 铬钼钢。 */
        CHROME_STEEL;

        public boolean resistsHydrogen() {
            return this != CARBON_STEEL;
        }
    }

    /** 满功率比例 ratio 下压缩机一秒能送的 mol。 */
    public static double compressorMol(double ratio) {
        return Math.max(0, Math.min(1, ratio)) * COMPRESSOR_WATTS / 1000.0 / COMPRESSION_KJ_PER_MOL;
    }

    public static GasMixture loop(Mixture gas, double temperatureK) {
        return new GasMixture(gas, LOOP_VOLUME_BLOCKS, temperatureK);
    }

    public static double pressureAtm(Mixture gas, double temperatureK) {
        return loop(gas, temperatureK).pressureAtm();
    }

    /** 回路在 200 atm 之内还装得下多少 mol。 */
    public static double room(Mixture gas, double temperatureK) {
        return loop(gas, temperatureK).room(MAX_ATM);
    }

    /** 含硫气体通过后的活性。 */
    public static double poisoned(double activity, double sulfurMol) {
        return Math.max(0, activity - SULFUR_POISON * Math.max(0, sulfurMol));
    }

    /** CO 暂时中毒后的有效活性。 */
    public static double effectiveActivity(double activity, Mixture gas) {
        double total = gas.totalMoles();
        double fraction = total <= 0 ? 0 : gas.amountOf(CARBON_MONOXIDE) / total;
        return Math.max(0, activity) * Math.max(0, 1 - fraction / CO_DEAD_FRACTION);
    }

    public static boolean inWindow(double temperatureK, double pressureAtm) {
        return temperatureK >= SynthesisReactions.HABER_MIN_K && temperatureK <= SynthesisReactions.HABER_MAX_K
                && pressureAtm >= SynthesisReactions.HABER_MIN_ATM - 1e-9;
    }

    public record Pass(Mixture gas, double ammoniaMade, double heatKJ) {}

    /** 气体过一次触媒床。 */
    public static Pass pass(Mixture gas, double temperatureK, double activity) {
        double effective = effectiveActivity(activity, gas);
        if (effective <= 0 || !inWindow(temperatureK, pressureAtm(gas, temperatureK))) {
            return new Pass(gas, 0, 0);
        }
        double total = gas.totalMoles();
        double ammonia = gas.amountOf(FluidSubstances.AMMONIA);
        // extent x of N2 + 3H2 → 2NH3 that brings the ammonia fraction to 15%: (a + 2x) / (n − 2x) = 0.15
        double toEquilibrium = (SINGLE_PASS * total - ammonia) / (2 + 2 * SINGLE_PASS);
        double extent = Math.max(0, Math.min(toEquilibrium * Math.min(1, effective),
                Math.min(gas.amountOf(FluidSubstances.NITROGEN), gas.amountOf(HYDROGEN) / 3)));
        if (extent <= 1e-12) {
            return new Pass(gas, 0, 0);
        }
        Mixture out = gas.plus(FluidSubstances.NITROGEN, -extent).plus(HYDROGEN, -3 * extent).plus(FluidSubstances.AMMONIA, 2 * extent);
        com.trtr.chem.ReactionLog.record(SynthesisReactions.HABER); // 平衡计算绕过 solve：自报
        return new Pass(out, 2 * extent, 2 * extent * H_AMMONIA);
    }

    /** 氨冷器的冷冻机，W。 */
    public static final double REFRIGERATION_WATTS = 2_000;
    /** 三种冷源各自每秒凝得下多少 mol 氨（压缩机满功率时每秒来 0.375 mol）：空气、紧挨着的水、满功率的冷冻机。 */
    public static final double AIR_COOLED_MOL = 0.1;
    public static final double WATER_COOLED_MOL = 0.2;
    public static final double REFRIGERATED_MOL = 0.4;

    /**
     * 氨冷器一秒凝得下的氨，mol。冷凝 1 mol 氨要带走 23 kJ，冷源带不走就凝不下来，氨留在回路里，到 15% 合成就停。
     *
     * @param refrigeration 冷冻机得到的功率比例 0～1
     */
    public static double condensingMol(double refrigeration, boolean water) {
        return condensingMol(refrigeration, water ? Heat.AMBIENT_K : Double.NaN);
    }

    /** 同上，按实际冷却水或冷却塔的底温（K）算：越凉温差越大、凝得越快，热过 {@link #COOLANT_MAX_K} 退回空冷。 */
    public static double condensingMol(double refrigeration, double coolantK) {
        double cooled = Double.isNaN(coolantK) || coolantK >= COOLANT_MAX_K
                ? AIR_COOLED_MOL
                : AIR_COOLED_MOL + (WATER_COOLED_MOL - AIR_COOLED_MOL) * (COOLANT_MAX_K - coolantK) / (COOLANT_MAX_K - Heat.AMBIENT_K);
        return Math.max(cooled, REFRIGERATED_MOL * Math.min(1, refrigeration));
    }

    /** 这一秒壳体受不受氢蚀。 */
    public static boolean attacked(Shell shell, Mixture gas, double temperatureK) {
        if (shell.resistsHydrogen() || temperatureK < ATTACK_K) {
            return false;
        }
        double total = gas.totalMoles();
        double partial = total <= 0 ? 0 : pressureAtm(gas, temperatureK) * gas.amountOf(HYDROGEN) / total;
        return partial >= ATTACK_ATM;
    }

    public static boolean bursts(int attackedSeconds) {
        return attackedSeconds >= SHELL_LIFE_SECONDS;
    }

    /** 新鲜气合不合格：氢氮比 2.5～3.5，CO 不到 0.5%，没有硫。 */
    public static boolean feedInSpec(Mixture gas) {
        double total = gas.totalMoles();
        double ratio = SynGas.hydrogenToNitrogen(gas);
        return total > 0 && ratio >= 2.5 && ratio <= 3.5 && gas.amountOf(CARBON_MONOXIDE) / total < 0.005
                && gas.amountOf(SULFUR_DIOXIDE) <= 0;
    }

    public static Mixture empty() {
        return Mixture.empty(Heat.AMBIENT_K);
    }

    private AmmoniaLoop() {}
}
