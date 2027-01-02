package com.trtr.process;

import static com.trtr.chem.ElectricSubstances.*;
import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;

import java.util.Map;
import java.util.Set;

import com.trtr.chem.ElectricReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 电解（docs/014 M4c 电解，docs/016 电化学）。法拉第定律：1 mol 电子 = 96.5 kC，
 * 耗电 = n × 96.5 kJ × E。这里的函数都是"通过若干 mol 电子，槽里的东西变成什么"，与电网无关。
 */
public final class Electrolysis {
    /** 1 mol 电子的电量，库仑。 */
    public static final double COULOMBS_PER_MOL = 96_500;
    public static final double WATER_MB_PER_MOL = Solution.WATER_MOLAR_MASS;

    /** 电解水要的碱液浓度，mol/L。 */
    public static final double MIN_LYE = 0.1;
    /** 精炼槽要的 CuSO4 与 H2SO4 浓度，mol/L。 */
    public static final double MIN_REFINING_SALT = 0.1;
    /** 阴极铜的纯度。 */
    public static final double CATHODE_PURITY = 0.9995;
    /** 电积锌：铜、铁超过这个浓度（mol/L）锌就返溶。 */
    public static final double ZINC_POISON = 0.01;
    /** 隔膜槽：盐只转化一半，出来的碱液含盐。 */
    public static final double DIAPHRAGM_CONVERSION = 0.5;
    /** 汞阴极槽：每 mol 烧碱流失的汞，mol。 */
    public static final double MERCURY_LOSS_PER_MOL = 0.002;
    /** 钠槽：CaCl2 至少占熔体这么多（mol 比）才能在 870 K 熔化。 */
    public static final double DOWNS_FLUX_FRACTION = 0.25;
    /** 铝槽：熔体里氧化铝低于这个质量分数就发生阳极效应。 */
    public static final double ANODE_EFFECT_ALUMINA = 0.02;
    /** 阳极效应时的槽压，V。 */
    public static final double ANODE_EFFECT_VOLTS = 30;
    /** 铝槽：每 mol 铝烧掉的碳阳极，mol。 */
    public static final double CARBON_PER_ALUMINUM = 0.75;

    /**
     * docs/014 电解表的一行。
     *
     * @param electrons   方程式转移的电子 mol 数
     * @param cellVolts   实际槽压
     * @param product     表里计量的产品
     * @param coefficient 产品在方程式里的系数
     * @param operatingK  熔盐槽的工作温度；水溶液为 0
     */
    public enum Process {
        COPPER_REFINING(null, 2, 0.3, COPPER, 1, 0),
        ZINC_WINNING(ElectricReactions.ZINC_ELECTROWINNING, 4, 3.5, ZINC, 2, 0),
        WATER_SPLITTING(ElectricReactions.WATER_ELECTROLYSIS, 4, 2.0, HYDROGEN, 2, 0),
        DIAPHRAGM(ElectricReactions.CHLOR_ALKALI, 2, 3.5, SODIUM_HYDROXIDE, 2, 0),
        MERCURY_CELL(ElectricReactions.CHLOR_ALKALI, 2, 4.2, SODIUM_HYDROXIDE, 2, 0),
        DOWNS(ElectricReactions.DOWNS_SODIUM, 2, 7.0, SODIUM, 2, 870),
        MAGNESIUM_CELL(ElectricReactions.MAGNESIUM_ELECTROLYSIS, 2, 6.0, MAGNESIUM, 1, 1000),
        HALL_HEROULT(ElectricReactions.HALL_HEROULT, 12, 4.2, ALUMINUM, 4, 1230);

        private final Reaction reaction;
        private final int electrons;
        private final double cellVolts;
        private final Substance product;
        private final int coefficient;
        private final double operatingK;

        Process(Reaction reaction, int electrons, double cellVolts, Substance product, int coefficient, double operatingK) {
            this.reaction = reaction;
            this.electrons = electrons;
            this.cellVolts = cellVolts;
            this.product = product;
            this.coefficient = coefficient;
            this.operatingK = operatingK;
        }

        public Reaction reaction() { return reaction; }
        public int electrons() { return electrons; }
        public double cellVolts() { return cellVolts; }
        public Substance product() { return product; }
        public double operatingK() { return operatingK; }
        public boolean molten() { return operatingK > 0; }

        /** 每 mol 产品要的电子 mol 数。 */
        public double electronsPerProduct() {
            return (double) electrons / coefficient;
        }
    }

    /** 电流 I 通过 seconds 秒送过去的电子，mol。 */
    public static double electronMol(double amperes, double seconds) {
        return amperes * seconds / COULOMBS_PER_MOL;
    }

    // ---- generic: a reaction driven by charge

    /** 一次电解的物料变化。extent 是方程式进行的 mol 数。 */
    public record Run(double extent, Mixture consumed, Mixture produced) {
        public static final Run NONE = new Run(0, Mixture.empty(Heat.AMBIENT_K), Mixture.empty(Heat.AMBIENT_K));

        public double electronMol(int electrons) {
            return extent * electrons;
        }
    }

    /** 让 electronMol 的电子通过：反应进行 electronMol ÷ n，受最缺的反应物限制。 */
    public static Run run(Reaction reaction, int electrons, Mixture pool, double electronMol) {
        double extent = electronMol / electrons;
        for (Map.Entry<Substance, Integer> entry : reaction.reactants().entrySet()) {
            extent = Math.min(extent, pool.amountOf(entry.getKey()) / entry.getValue());
        }
        if (extent <= 1e-12) return Run.NONE;
        com.trtr.chem.ReactionLog.record(reaction); // 电解绕过 Reaction.solve：自报（docs/035 笔记本记录）
        Mixture consumed = Mixture.empty(Heat.AMBIENT_K);
        Mixture produced = Mixture.empty(Heat.AMBIENT_K);
        for (Map.Entry<Substance, Integer> entry : reaction.reactants().entrySet()) {
            consumed = consumed.plus(entry.getKey(), extent * entry.getValue());
        }
        for (Map.Entry<Substance, Integer> entry : reaction.products().entrySet()) {
            produced = produced.plus(entry.getKey(), extent * entry.getValue());
        }
        return new Run(extent, consumed, produced);
    }

    // ---- aqueous cells

    /** 从阳极逸出的气体。HCl 之类留在溶液里。 */
    private static final Set<Substance> ANODE_GASES = Set.of(OXYGEN, CHLORINE);

    /**
     * 水溶液电解一步的结果。
     *
     * @param solution   槽里剩下的溶液
     * @param deposit    阴极上析出的金属
     * @param cathodeGas 阴极气体（氢）
     * @param anodeGas   阳极气体（氧、氯）
     * @param electrons  实际用掉的电子 mol
     */
    public record Aqueous(Solution solution, Mixture deposit, Mixture cathodeGas, Mixture anodeGas, double electrons) {
        public boolean ran() {
            return electrons > 1e-12;
        }
    }

    private static Aqueous idle(Solution solution) {
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        return new Aqueous(solution, none, none, none, 0);
    }

    private static boolean isMetal(Substance substance) {
        return substance.formula().atoms().size() == 1 && substance != HYDROGEN && !ANODE_GASES.contains(substance);
    }

    /** 以溶液里的溶质和水为反应物通电；产物按去向分开。 */
    public static Aqueous aqueous(Reaction reaction, int electrons, Solution solution, double electronMol) {
        Mixture pool = solution.solutes().plus(WATER, solution.waterMb() / WATER_MB_PER_MOL);
        Run run = run(reaction, electrons, pool, electronMol);
        if (run.extent() <= 0) return idle(solution);
        Mixture solutes = solution.solutes();
        double water = solution.waterMb();
        for (Map.Entry<Substance, Double> entry : run.consumed().asMap().entrySet()) {
            if (entry.getKey() == WATER) water -= entry.getValue() * WATER_MB_PER_MOL;
            else solutes = solutes.plus(entry.getKey(), -entry.getValue());
        }
        Mixture deposit = Mixture.empty(Heat.AMBIENT_K);
        Mixture cathodeGas = Mixture.empty(Heat.AMBIENT_K);
        Mixture anodeGas = Mixture.empty(Heat.AMBIENT_K);
        for (Map.Entry<Substance, Double> entry : run.produced().asMap().entrySet()) {
            Substance substance = entry.getKey();
            if (substance == HYDROGEN) cathodeGas = cathodeGas.plus(substance, entry.getValue());
            else if (ANODE_GASES.contains(substance)) anodeGas = anodeGas.plus(substance, entry.getValue());
            else if (isMetal(substance)) deposit = deposit.plus(substance, entry.getValue());
            else if (substance == WATER) water += entry.getValue() * WATER_MB_PER_MOL;
            else solutes = solutes.plus(substance, entry.getValue());
        }
        Solution left = Solution.of(Math.max(0, water), solutes, solution.suspended(), solution.temperatureK());
        return new Aqueous(left, deposit, cathodeGas, anodeGas, run.electronMol(electrons));
    }

    /** 电解水：铁电极，要 KOH 或 NaOH 碱液导电。氢在阴极、氧在阳极，分开出来。 */
    public static Aqueous water(Solution lye, double electronMol) {
        if (lye.concentration(POTASSIUM_HYDROXIDE) + lye.concentration(SODIUM_HYDROXIDE) < MIN_LYE) return idle(lye);
        return aqueous(Process.WATER_SPLITTING.reaction(), Process.WATER_SPLITTING.electrons(), lye, electronMol);
    }

    /** 电积锌的溶液是否被铜、铁污染（锌一边沉积一边返溶）。 */
    public static boolean zincPoisoned(Solution solution) {
        return solution.concentration(COPPER_SULFATE) > ZINC_POISON || solution.concentration(FERROUS_SULFATE) > ZINC_POISON;
    }

    /** 电积锌。溶液没除净铜铁时，电照样耗，只放出氢和氧，得不到锌。 */
    public static Aqueous zinc(Solution solution, double electronMol) {
        if (solution.concentration(ZINC_SULFATE) <= 0) return idle(solution);
        if (zincPoisoned(solution)) {
            return aqueous(Process.WATER_SPLITTING.reaction(), Process.WATER_SPLITTING.electrons(), solution, electronMol);
        }
        return aqueous(Process.ZINC_WINNING.reaction(), Process.ZINC_WINNING.electrons(), solution, electronMol);
    }

    /**
     * 氯碱一步的结果。隔膜槽的烧碱留在 brine 里（含盐）；汞阴极槽的烧碱单独出来（caustic），是纯的。
     */
    public record ChlorAlkali(Solution brine, double causticMol, Mixture cathodeGas, Mixture anodeGas,
            double mercuryLost, double electrons) {
        public boolean ran() {
            return electrons > 1e-12;
        }
    }

    /** 隔膜槽：盐转化到一半为止（NaOH 的量追上剩下的 NaCl）。 */
    public static ChlorAlkali diaphragm(Solution brine, double electronMol) {
        double salt = brine.solutes().amountOf(SODIUM_CHLORIDE);
        double caustic = brine.solutes().amountOf(SODIUM_HYDROXIDE);
        // Converting x more leaves salt - x and caustic + x: stop where they meet the conversion limit.
        double room = Math.max(0, (salt * DIAPHRAGM_CONVERSION - caustic * (1 - DIAPHRAGM_CONVERSION)));
        Aqueous step = aqueous(Process.DIAPHRAGM.reaction(), Process.DIAPHRAGM.electrons(), brine, Math.min(electronMol, room));
        return new ChlorAlkali(step.solution(), 0, step.cathodeGas(), step.anodeGas(), 0, step.electrons());
    }

    /** 室温下饱和的水汽：每 mol 氯带走的水，mol。 */
    public static final double CHLORINE_VAPOUR = 0.023;

    /** 从水里出来的一份气体：里面有氯就补足水汽。 */
    public static Mixture moist(Mixture gas) {
        double lacking = gas.amountOf(CHLORINE) * CHLORINE_VAPOUR - gas.amountOf(WATER);
        return lacking > 1e-9 ? gas.plus(WATER, lacking) : gas;
    }

    /** 溶液里放出这份气体之后还剩的溶液：带走的水汽从水里扣。 */
    public static Solution dried(Solution solution, Mixture dry, Mixture moist) {
        double carried = moist.amountOf(WATER) - dry.amountOf(WATER);
        return carried <= 0 ? solution : solution.withWater(Math.max(0, solution.waterMb() - carried * Solution.WATER_MOLAR_MASS));
    }

    /** 汞阴极槽的淡盐水：食盐降到这个浓度（mol/L，进槽浓度的一半；再稀压降就把槽烧开）就算用过了，槽停下来把它放走，换浓盐水进来。 */
    public static final double MERCURY_SPENT_BRINE = 2.5;

    /** 汞阴极槽：钠进汞齐，在解汞器里成纯碱液；每 mol 烧碱流失一点汞。没有汞就不工作。 */
    public static ChlorAlkali mercury(Solution brine, double mercuryMol, double electronMol) {
        double limit = mercuryMol / MERCURY_LOSS_PER_MOL;
        Aqueous step = aqueous(Process.MERCURY_CELL.reaction(), Process.MERCURY_CELL.electrons(), brine, Math.min(electronMol, limit));
        if (!step.ran()) return new ChlorAlkali(brine, 0, step.cathodeGas(), step.anodeGas(), 0, 0);
        double made = step.electrons();
        Solution without = step.solution().withSolutes(step.solution().solutes().plus(SODIUM_HYDROXIDE, -made));
        return new ChlorAlkali(without, made, step.cathodeGas(), step.anodeGas(), made * MERCURY_LOSS_PER_MOL, made);
    }

    // ---- copper refining

    /** 留在电解液里的贱金属 → 它的硫酸盐。 */
    private static final Map<Substance, Substance> BASE_METALS = Map.of(
            IRON, FERROUS_SULFATE, ZINC, ZINC_SULFATE, NICKEL, NICKEL_SULFATE);

    /**
     * 铜精炼一步的结果。
     *
     * @param anode       剩下的粗铜阳极
     * @param cathode     这一步析出的阴极铜
     * @param slime       这一步落下的阳极泥（金、银、铂和不溶的夹杂）
     * @param electrolyte 电解液
     */
    public record Refining(Mixture anode, Mixture cathode, Mixture slime, Solution electrolyte, double electrons) {
        public boolean ran() {
            return electrons > 1e-12;
        }
    }

    public static boolean refiningElectrolyte(Solution electrolyte) {
        return electrolyte.concentration(COPPER_SULFATE) >= MIN_REFINING_SALT
                && electrolyte.concentration(SULFURIC_ACID) >= MIN_REFINING_SALT;
    }

    /**
     * 电解精炼铜（docs/016：没有净反应，n = 2）。阳极按成分均匀溶解：铜和比铜活泼的金属（Fe、Zn、Ni）
     * 各用 2 个电子进入溶液；比铜惰性的（Ag、Au、Pt）和不导电的夹杂不耗电，落成阳极泥。
     * 阴极只析出铜，所以贱金属溶进去多少，溶液里的 CuSO4 就少多少。
     */
    public static Refining refineCopper(Mixture anode, Solution electrolyte, double electronMol) {
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        double copper = anode.amountOf(COPPER);
        double soluble = copper;
        for (Substance base : BASE_METALS.keySet()) soluble += anode.amountOf(base);
        if (electronMol <= 0 || soluble <= 1e-9 || !refiningElectrolyte(electrolyte)) {
            return new Refining(anode, none, none, electrolyte, 0);
        }
        double fraction = Math.min(1, electronMol / 2 / soluble);
        double baseDissolved = (soluble - copper) * fraction;
        // The bath loses as much copper as base metal went in; it cannot go below empty.
        double bathCopper = electrolyte.solutes().amountOf(COPPER_SULFATE);
        if (baseDissolved > bathCopper) {
            fraction *= bathCopper / baseDissolved;
            baseDissolved = bathCopper;
        }
        if (fraction <= 1e-12) return new Refining(anode, none, none, electrolyte, 0);
        Mixture dissolved = anode.scaled(fraction);
        Mixture solutes = electrolyte.solutes();
        Mixture slime = none;
        for (Map.Entry<Substance, Double> entry : dissolved.asMap().entrySet()) {
            Substance sulfate = BASE_METALS.get(entry.getKey());
            if (sulfate != null) solutes = solutes.plus(sulfate, entry.getValue());
            else if (entry.getKey() != COPPER) slime = slime.plus(entry.getKey(), entry.getValue());
        }
        double plated = soluble * fraction;
        solutes = solutes.plus(COPPER_SULFATE, -baseDissolved);
        Mixture cathode = Mixture.of(Heat.AMBIENT_K, COPPER, plated);
        // A trace of iron comes down with the copper when the bath is dirty: 99.95%.
        double iron = Math.min(solutes.amountOf(FERROUS_SULFATE), plated * (1 - CATHODE_PURITY));
        if (iron > 0) {
            cathode = cathode.plus(COPPER, -iron).plus(IRON, iron);
            solutes = solutes.plus(FERROUS_SULFATE, -iron).plus(COPPER_SULFATE, iron);
        }
        Mixture left = fraction >= 1 ? none : anode.scaled(1 - fraction);
        return new Refining(left, cathode, slime, electrolyte.withSolutes(solutes), plated * 2);
    }

    // ---- molten salts

    /**
     * 熔盐电解一步的结果。
     *
     * @param bath        剩下的熔体
     * @param metal       出的金属，mol
     * @param carbonUsed  烧掉的碳阳极，mol（只有铝槽）
     * @param gas         阳极气体
     * @param anodeEffect 铝槽缺料：槽压突升到 30 V 以上，不出铝
     */
    public record Molten(Mixture bath, double metal, double carbonUsed, Mixture gas, boolean anodeEffect, double electrons) {
        public boolean ran() {
            return electrons > 1e-12;
        }
    }

    /** 熔体在这个温度下是不是熔化的、能不能电解。 */
    public static boolean moltenReady(Process process, Mixture bath, double temperatureK) {
        if (temperatureK < process.operatingK() || bath.isEmpty()) return false;
        return switch (process) {
            case DOWNS -> bath.amountOf(CALCIUM_CHLORIDE) >= (DOWNS_FLUX_FRACTION - 1e-9) * bath.totalMoles() && bath.contains(SODIUM_CHLORIDE);
            case MAGNESIUM_CELL -> bath.contains(MAGNESIUM_CHLORIDE);
            case HALL_HEROULT -> bath.contains(CRYOLITE);
            default -> false;
        };
    }

    /** 冰晶石熔体里氧化铝的质量分数。 */
    public static double aluminaFraction(Mixture bath) {
        double mass = bath.totalMass();
        return mass <= 0 ? 0 : bath.amountOf(ALUMINA) * ALUMINA.molarMass() / mass;
    }

    /** 氧化铝加少了：阳极效应。 */
    public static boolean anodeEffect(Mixture bath) {
        return bath.contains(CRYOLITE) && aluminaFraction(bath) <= ANODE_EFFECT_ALUMINA + 1e-9;
    }

    /** 这一槽此刻的槽压：正常是表里的值，阳极效应时 30 V。 */
    public static double cellVolts(Process process, Mixture bath) {
        return process == Process.HALL_HEROULT && anodeEffect(bath) ? ANODE_EFFECT_VOLTS : process.cellVolts();
    }

    /**
     * 熔盐电解：钠、镁、铝。carbon 是铝槽碳阳极里还剩的碳（别的槽不用，传 0）。
     * 铝槽只把氧化铝用到阳极效应的界限为止；到了界限就不再出铝。
     */
    public static Molten molten(Process process, Mixture bath, double carbon, double temperatureK, double electronMol) {
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        if (electronMol <= 0 || !moltenReady(process, bath, temperatureK)) {
            return new Molten(bath, 0, 0, none, false, 0);
        }
        Mixture pool = bath;
        if (process == Process.HALL_HEROULT) {
            if (anodeEffect(bath)) return new Molten(bath, 0, 0, none, true, 0);
            // Alumina that may be used before its mass fraction falls to the limit.
            double rest = bath.totalMass() - bath.amountOf(ALUMINA) * ALUMINA.molarMass();
            double floor = ANODE_EFFECT_ALUMINA / (1 - ANODE_EFFECT_ALUMINA) * rest / ALUMINA.molarMass();
            pool = bath.plus(ALUMINA, -Math.min(bath.amountOf(ALUMINA), floor)).plus(CARBON, carbon);
        }
        Run run = run(process.reaction(), process.electrons(), pool, electronMol);
        if (run.extent() <= 0) return new Molten(bath, 0, 0, none, false, 0);
        Mixture left = bath;
        double carbonUsed = 0;
        for (Map.Entry<Substance, Double> entry : run.consumed().asMap().entrySet()) {
            if (entry.getKey() == CARBON) carbonUsed = entry.getValue();
            else left = left.plus(entry.getKey(), -entry.getValue());
        }
        Mixture gas = run.produced().filter(substance -> substance == CHLORINE || substance == CARBON_DIOXIDE);
        return new Molten(left, run.produced().amountOf(process.product()), carbonUsed, gas, false,
                run.electronMol(process.electrons()));
    }

    /** 熔盐槽的焦耳热平衡：热源是 I²R（{@link CellVoltage#heatWatts}），壳体按额定电流维持工作温度以上 50 K 散热；电流不足时散失大于发热量，熔体慢慢冻住。 */
    public static double potTemperature(Process process, double temperatureK, double ratio, double ambientK) {
        if (!process.molten()) return ambientK;
        double fullWatts = CellVoltage.heatWatts(process, CellVoltage.DESIGN_AMPERES, 0);
        double r = Math.max(0, Math.min(1, ratio));
        double inWatts = fullWatts * r * r;
        double ua = fullWatts / (process.operatingK() + 50 - Heat.AMBIENT_K);
        double capacity = ua * 50.0;
        double eq = ambientK + inWatts / ua;
        return eq + (temperatureK - eq) * Math.exp(-ua / capacity);
    }

    private Electrolysis() {}
}
