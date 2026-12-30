package com.trtr.process;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.process.Electrolysis.Process;

/**
 * 电解槽的槽压（docs/014 M4c「没做的」第一条）：
 *
 * <pre>
 * 槽压 = 分解电压（含电极过电位） + I × R        R = 极距 ÷（电导率 × 极板面积）
 * 电导率 = 参考电导率 × min(1, 载流离子浓度 ÷ 参考浓度)，最低按参考值的 2% 算
 * </pre>
 *
 * 014 电解表里的"实际槽压"是设计点的值：1000 A（各槽的最大档）、电解液够浓。电流小一档，电流密度小，
 * 溶液电阻上的压降跟着小，同一条 110 V 母线上能多串几只槽，每 mol 产品的耗电就低；电解液稀了电阻大，
 * 压降大，串得少，热也多。I²R 全部变成电解液的热：设计点比环境高 40 K，电阻大三倍就烧开。
 *
 * <pre>
 *              分解电压  设计槽压  极距 m   极板 m²  参考电导率 S/m  载流离子（参考浓度 mol/L）
 * 铜精炼        0.05     0.3      0.030   2.0      60             H2SO4 + CuSO4（2）
 * 电积锌        2.6      3.5      0.036   1.0      40             ZnSO4 + H2SO4（2）
 * 电解水        1.6      2.0      0.024   1.0      60             KOH + NaOH（5）
 * 隔膜槽        2.3      3.5      0.030   1.0      25             NaCl + NaOH（5）
 * 汞阴极槽      3.2      4.2      0.025   1.0      25             NaCl（5）
 * 钠（熔盐）    3.4      7.0      0.090   0.1      250            —
 * 镁（熔盐）    2.7      6.0      0.066   0.1      200            —
 * 铝（熔盐）    1.7      4.2      0.055   0.1      220            —
 * </pre>
 */
public final class CellVoltage {
    /** 014 表里的槽压对应的电流：每只槽 1000 A。 */
    public static final double DESIGN_AMPERES = 1000;
    /** 电解液再稀，电导率也不低于参考值的这个比例（纯水也有一点杂质离子）。 */
    public static final double MIN_CONDUCTIVITY_FACTOR = 0.02;
    /** 设计点（1000 A、参考浓度）电解液比环境高出的温度，K。 */
    public static final double DESIGN_RISE_K = 40;
    public static final double WATER_HEAT_J_PER_G_K = 4.18;
    public static final double WATER_VAPORISATION_J_PER_G = 2260;

    /** 一种槽的几何与电化学参数。 */
    public record Cell(double decompositionVolts, double gapM, double areaM2, double referenceMolPerL) {}

    public static Cell cell(Process process) {
        return switch (process) {
            case COPPER_REFINING -> new Cell(0.05, 0.030, 2.0, 2);
            case ZINC_WINNING -> new Cell(2.6, 0.036, 1.0, 2);
            case WATER_SPLITTING -> new Cell(1.6, 0.024, 1.0, 5);
            case DIAPHRAGM -> new Cell(2.3, 0.030, 1.0, 5);
            case MERCURY_CELL -> new Cell(3.2, 0.025, 1.0, 5);
            case DOWNS -> new Cell(3.4, 0.090, 0.1, 0);
            case MAGNESIUM_CELL -> new Cell(2.7, 0.066, 0.1, 0);
            case HALL_HEROULT -> new Cell(1.7, 0.055, 0.1, 0);
        };
    }

    /** 设计点的槽电阻，Ω：（表里的槽压 − 分解电压）÷ 1000 A。 */
    public static double referenceOhm(Process process) {
        return (process.cellVolts() - cell(process).decompositionVolts()) / DESIGN_AMPERES;
    }

    /** 够浓的电解液的电导率，S/m。由极距、极板面积和设计点电阻反推，表在类注释里。 */
    public static double referenceConductivity(Process process) {
        Cell cell = cell(process);
        return cell.gapM() / (cell.areaM2() * referenceOhm(process));
    }

    /** 电导率相对参考值的比例：浓度不到参考浓度按比例降，熔盐恒为 1。 */
    public static double conductivityFactor(Process process, double molPerL) {
        double reference = cell(process).referenceMolPerL();
        if (reference <= 0) return 1;
        return Math.max(MIN_CONDUCTIVITY_FACTOR, Math.min(1, molPerL / reference));
    }

    /** 这种浓度下的槽电阻，Ω = 极距 ÷（电导率 × 面积）。 */
    public static double ohm(Process process, double molPerL) {
        Cell cell = cell(process);
        return cell.gapM() / (referenceConductivity(process) * conductivityFactor(process, molPerL) * cell.areaM2());
    }

    /** 极板上的电流密度，A/m²。 */
    public static double currentDensity(Process process, double amperes) {
        return amperes / cell(process).areaM2();
    }

    /** 槽压 = 分解电压 + I × R。 */
    public static double volts(Process process, double amperes, double molPerL) {
        return cell(process).decompositionVolts() + Math.max(0, amperes) * ohm(process, molPerL);
    }

    /** 溶液里载流的离子浓度，mol/L：各种槽看各自的电解质。熔盐槽返回 0（不用）。 */
    public static double carrier(Process process, Solution electrolyte) {
        return switch (process) {
            case COPPER_REFINING -> electrolyte.concentration(FluidSubstances.SULFURIC_ACID)
                    + electrolyte.concentration(FluidSubstances.COPPER_SULFATE);
            case ZINC_WINNING -> electrolyte.concentration(ElectricSubstances.ZINC_SULFATE)
                    + electrolyte.concentration(FluidSubstances.SULFURIC_ACID);
            case WATER_SPLITTING -> electrolyte.concentration(FluidSubstances.POTASSIUM_HYDROXIDE)
                    + electrolyte.concentration(FluidSubstances.SODIUM_HYDROXIDE);
            case DIAPHRAGM -> electrolyte.concentration(FluidSubstances.SODIUM_CHLORIDE)
                    + electrolyte.concentration(FluidSubstances.SODIUM_HYDROXIDE);
            case MERCURY_CELL -> electrolyte.concentration(FluidSubstances.SODIUM_CHLORIDE);
            default -> 0;
        };
    }

    /** 这一槽此刻在给定电流下的槽压：铝槽阳极效应时 30 V，其余按分解电压加压降。bath 是熔盐，electrolyte 是水溶液。 */
    public static double volts(Process process, Mixture bath, Solution electrolyte, double amperes) {
        if (process == Process.HALL_HEROULT && Electrolysis.anodeEffect(bath)) return Electrolysis.ANODE_EFFECT_VOLTS;
        return volts(process, amperes, carrier(process, electrolyte));
    }

    /** 每 mol 产品的耗电，kJ = n × 96.5 × 槽压。 */
    public static double kilojoulesPerMol(Process process, double amperes, double molPerL) {
        return process.electronsPerProduct() * Electrolysis.KJ_PER_MOL_VOLT * volts(process, amperes, molPerL);
    }

    /** 一条 110 V 母线上最多串几只这样的槽。 */
    public static int cellsOnBus(Process process, double amperes, double molPerL) {
        return (int) Math.floor(com.trtr.network.ElectricSettlement.BUS_VOLTS / volts(process, amperes, molPerL) + 1e-9);
    }

    /** 变成热的那部分功率，W = I²R。 */
    public static double heatWatts(Process process, double amperes, double molPerL) {
        return amperes * amperes * ohm(process, molPerL);
    }

    /** 一直这样通电，电解液最后比环境高多少 K：设计点 40 K，随 I²R 变。 */
    public static double steadyRiseK(Process process, double amperes, double molPerL) {
        return DESIGN_RISE_K * heatWatts(process, amperes, molPerL) / (DESIGN_AMPERES * DESIGN_AMPERES * referenceOhm(process));
    }

    /**
     * 通一秒电给电解液加的温度，K。容器自己每秒向环境靠近 {@link Heat#COOLING_RATE}，两边平衡在 {@link #steadyRiseK}。
     */
    public static double warmingPerSecondK(Process process, double amperes, double molPerL) {
        return steadyRiseK(process, amperes, molPerL) * Heat.COOLING_RATE / (1 - Heat.COOLING_RATE);
    }

    /** 电解液已经到沸点，多出来的 excessK 的热把水烧开跑掉：返回蒸发的水，mB。 */
    public static double boilOffMb(double solutionMassG, double excessK) {
        return Math.max(0, solutionMassG * WATER_HEAT_J_PER_G_K * excessK / WATER_VAPORISATION_J_PER_G);
    }

    /** 通一秒电之后的电解液：升温；到了沸点，多出来的热把水蒸走（溶质留下，电解液越烧越浓）。 */
    public static Solution warm(Process process, Solution electrolyte, double amperes) {
        if (amperes <= 0 || electrolyte.isEmpty() || process.molten()) return electrolyte;
        double next = electrolyte.temperatureK() + warmingPerSecondK(process, amperes, carrier(process, electrolyte));
        if (next <= Solutions.BOILING_K) return electrolyte.atTemperature(next);
        double boiled = Math.min(electrolyte.waterMb(), boilOffMb(electrolyte.massG(), next - Solutions.BOILING_K));
        return electrolyte.withWater(electrolyte.waterMb() - boiled).atTemperature(Solutions.BOILING_K);
    }

    private CellVoltage() {}
}
