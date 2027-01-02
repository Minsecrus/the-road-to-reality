package com.trtr.process;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Electrolysis.Process;

/**
 * 一只电解槽里的一切（docs/014 M4c、docs/016）：阳极还剩多少、熔盐、阴极上攒了什么、槽有多热。水溶液槽的电解液在下面的容器里，每秒递进来。
 * 每秒一步 {@link #second}，规则在 {@link Electrolysis}、{@link CellVoltage}、{@link Plating}。方块实体真通电的和试算（{@link CellTrial}）往前推的是同一步。
 */
public final class ElectrolyticCell {
    public static final double PLATING_VOLTS = 2.0;
    private static final Mixture NONE = Mixture.empty(Heat.AMBIENT_K);

    /** 哪一种电解；电镀是 null。 */
    private final Process process;
    /** 一块方块里串联的小槽数。 */
    private final int tanks;

    private Mixture anode = NONE, bath = NONE, deposit = NONE, slime = NONE;
    private double temperature = Heat.AMBIENT_K, caustic, mercury, plated;
    /** 电镀槽里挂着工件。 */
    private boolean hung;

    public ElectrolyticCell(Process process, int tanks) {
        this.process = process;
        this.tanks = tanks;
    }

    public ElectrolyticCell copy() {
        ElectrolyticCell out = new ElectrolyticCell(process, tanks);
        out.restore(anode, bath, deposit, slime, temperature, caustic, mercury, plated, hung);
        return out;
    }

    public void restore(Mixture anode, Mixture bath, Mixture deposit, Mixture slime, double temperature, double caustic, double mercury, double plated, boolean hung) {
        this.anode = anode;
        this.bath = bath;
        this.deposit = deposit;
        this.slime = slime;
        this.temperature = temperature;
        this.caustic = caustic;
        this.mercury = mercury;
        this.plated = plated;
        this.hung = hung;
    }

    public Process process() { return process; }
    public int tanks() { return tanks; }
    public boolean molten() { return process != null && process.molten(); }
    public Mixture anode() { return anode; }
    public Mixture bath() { return bath; }
    public Mixture deposit() { return deposit; }
    public Mixture slime() { return slime; }
    public double temperatureK() { return temperature; }
    public double caustic() { return caustic; }
    public double mercury() { return mercury; }
    /** 镀上去多少金属，mol。 */
    public double plated() { return plated; }
    public boolean hung() { return hung; }

    public void setAnode(Mixture now) { anode = now; }
    public void setBath(Mixture now) { bath = now; }
    public void setDeposit(Mixture now) { deposit = now; }
    public void setSlime(Mixture now) { slime = now; }
    public void setCaustic(double mol) { caustic = mol; }
    public void setMercury(double mol) { mercury = mol; }
    public void setTemperature(double kelvin) { temperature = kelvin; }

    /** 挂上、取下工件；镀层从头镀起。 */
    public void hang(boolean there) {
        hung = there;
        plated = 0;
    }

    /** 通得了电、有东西可电解。electrolyte 是下面容器里的，熔盐槽不看它。 */
    public boolean ready(Solution electrolyte) {
        if (molten()) {
            return switch (process) {
                case DOWNS -> bath.contains(FluidSubstances.SODIUM_CHLORIDE);
                case MAGNESIUM_CELL -> bath.contains(FluidSubstances.MAGNESIUM_CHLORIDE);
                default -> bath.contains(ElectricSubstances.CRYOLITE) && anode.amountOf(TRTRSubstances.CARBON) > 1e-6;
            };
        }
        if (electrolyte.isEmpty()) return false;
        if (process == null) return hung && plated < Plating.COAT_MOL - 1e-9 && Plating.bathMetal(electrolyte) != null;
        Mixture solutes = electrolyte.solutes();
        return switch (process) {
            case COPPER_REFINING -> !anode.isEmpty() && Electrolysis.refiningElectrolyte(electrolyte);
            case ZINC_WINNING -> solutes.amountOf(ElectricSubstances.ZINC_SULFATE) > 1e-6;
            case WATER_SPLITTING -> electrolyte.concentration(FluidSubstances.POTASSIUM_HYDROXIDE)
                    + electrolyte.concentration(FluidSubstances.SODIUM_HYDROXIDE) >= Electrolysis.MIN_LYE;
            case DIAPHRAGM -> solutes.amountOf(FluidSubstances.SODIUM_CHLORIDE) * Electrolysis.DIAPHRAGM_CONVERSION
                    - solutes.amountOf(FluidSubstances.SODIUM_HYDROXIDE) * (1 - Electrolysis.DIAPHRAGM_CONVERSION) > 1e-6;
            // A mercury cell is fed strong brine and sends it back depleted, not exhausted: below half the
            // reference strength the IR drop would boil the cell (CellVoltage), so it stops and lets the brine go.
            case MERCURY_CELL -> mercury > 1e-6 && electrolyte.concentration(FluidSubstances.SODIUM_CHLORIDE) >= Electrolysis.MERCURY_SPENT_BRINE;
            default -> false;
        };
    }

    /** 这一块在 amperes 下两端的电压：分解电压，加上电流过电解液的压降。 */
    public double volts(Solution electrolyte, double amperes) {
        return tanks * (process == null ? PLATING_VOLTS : CellVoltage.volts(process, bath, electrolyte, amperes));
    }

    /** 其中真正用来分解的那一份，V；剩下的全变成热。 */
    public double decompositionVolts() {
        return tanks * (process == null ? PLATING_VOLTS : CellVoltage.cell(process).decompositionVolts());
    }

    /** 载流的离子浓度，mol/L；熔盐槽是化学上要的那样料占熔体的几成。 */
    public double strength(Solution electrolyte) {
        if (!molten()) return process == null ? plating(electrolyte) : CellVoltage.carrier(process, electrolyte);
        double all = Math.max(1e-9, bath.totalMoles());
        return switch (process) {
            case DOWNS -> bath.amountOf(FluidSubstances.SODIUM_CHLORIDE) / all;
            case MAGNESIUM_CELL -> bath.amountOf(FluidSubstances.MAGNESIUM_CHLORIDE) / all;
            default -> Electrolysis.aluminaFraction(bath);
        };
    }

    private static double plating(Solution electrolyte) {
        Plating.Metal metal = Plating.bathMetal(electrolyte);
        return metal == null ? 0 : electrolyte.concentration(metal.salt());
    }

    /**
     * 一秒里的事。
     *
     * @param made        出了东西
     * @param electrolyte 走完这一秒的电解液；熔盐槽原样还回来
     * @param coated      工件刚好镀满
     * @param starved     铝槽缺氧化铝：阳极效应
     */
    public record Second(boolean made, Solution electrolyte, Mixture cathodeGas, Mixture anodeGas, double mercuryLost, boolean coated, boolean starved) {}

    /**
     * 通一秒的电。
     *
     * @param amperes 每只小槽里的电流；load 是它与额定电流 rated 之比，熔盐槽靠它保温
     */
    public Second second(Solution electrolyte, double amperes, double load, double rated, double ambientK) {
        double electrons = Electrolysis.electronMol(amperes, 1) * tanks;
        if (molten()) return molten(electrolyte, electrons, load, ambientK);
        if (electrons <= 0 || electrolyte.isEmpty()) return idle(electrolyte, false);
        Second step = aqueous(electrolyte, electrons);
        // The IR drop ends up as heat in the electrolyte; past the boiling point it boils water off. Capped at the rating:
        // tests skip time by passing a whole faraday in one call, which is not a real current.
        return !step.made || process == null ? step
                : new Second(true, CellVoltage.warm(process, step.electrolyte, Math.min(amperes, rated)), step.cathodeGas, step.anodeGas, step.mercuryLost, step.coated, false);
    }

    private static Second idle(Solution electrolyte, boolean starved) {
        return new Second(false, electrolyte, NONE, NONE, 0, false, starved);
    }

    private Second aqueous(Solution solution, double electrons) {
        if (process == null) {
            Plating.Metal metal = Plating.bathMetal(solution);
            if (metal == null || !hung || plated >= Plating.COAT_MOL - 1e-9) return idle(solution, false);
            Electrolysis.Aqueous step = Plating.step(metal, solution, Math.min(electrons, (Plating.COAT_MOL - plated) * metal.electronsPerMol()));
            if (!step.ran()) return idle(solution, false);
            plated += step.deposit().totalMoles();
            return new Second(true, step.solution(), NONE, step.anodeGas(), 0, plated >= Plating.COAT_MOL - 1e-9, false);
        }
        switch (process) {
            case COPPER_REFINING -> {
                Electrolysis.Refining step = Electrolysis.refineCopper(anode, solution, electrons);
                if (!step.ran()) return idle(solution, false);
                anode = step.anode();
                deposit = deposit.plusAll(step.cathode());
                slime = slime.plusAll(step.slime());
                return new Second(true, step.electrolyte(), NONE, NONE, 0, false, false);
            }
            case DIAPHRAGM, MERCURY_CELL -> {
                Electrolysis.ChlorAlkali step = process == Process.DIAPHRAGM ? Electrolysis.diaphragm(solution, electrons) : Electrolysis.mercury(solution, mercury, electrons);
                if (!step.ran()) return idle(solution, false);
                caustic += step.causticMol();
                mercury = Math.max(0, mercury - step.mercuryLost());
                Mixture chlorine = Electrolysis.moist(step.anodeGas()); // 盐水里出来的氯带水汽
                return new Second(true, Electrolysis.dried(step.brine(), step.anodeGas(), chlorine), step.cathodeGas(), chlorine, step.mercuryLost(), false, false);
            }
            default -> {
                Electrolysis.Aqueous step = process == Process.WATER_SPLITTING ? Electrolysis.water(solution, electrons) : Electrolysis.zinc(solution, electrons);
                if (!step.ran()) return idle(solution, false);
                deposit = deposit.plusAll(step.deposit());
                return new Second(!step.deposit().isEmpty() || process == Process.WATER_SPLITTING, step.solution(), step.cathodeGas(), step.anodeGas(), 0, false, false);
            }
        }
    }

    private Second molten(Solution electrolyte, double electrons, double load, double ambientK) {
        temperature = Electrolysis.potTemperature(process, temperature, load, ambientK);
        boolean starved = process == Process.HALL_HEROULT && Electrolysis.anodeEffect(bath);
        if (electrons <= 0) return idle(electrolyte, starved);
        Electrolysis.Molten step = Electrolysis.molten(process, bath, anode.amountOf(TRTRSubstances.CARBON), temperature, electrons);
        if (!step.ran()) return idle(electrolyte, starved);
        bath = step.bath();
        deposit = deposit.plus(process.product(), step.metal());
        if (step.carbonUsed() > 0) anode = anode.plus(TRTRSubstances.CARBON, -step.carbonUsed());
        return new Second(true, electrolyte, NONE, step.gas(), 0, false, starved);
    }
}
