package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Solution;
import com.trtr.network.SeriesCellGroup;

/**
 * 电解槽的试算：把槽和下面那缸电解液抄一份，照它们自己的一秒往前推。电流、槽温、浓度、极板在这里自己牵着自己：
 * 电流大，压降大，液就热；越电解液越稀，压降更大，槽压顶到母线，就谁也通不过去。
 * 推的是不再添料、不再换液的样子；一排槽当它们都和这一只一样。
 */
public final class CellTrial {
    /** 为什么停。 */
    public enum End {
        /** 推到头还在出东西。 */
        GOES_ON,
        /** 电解液、熔体里的料用完了。 */
        SPENT,
        /** 阳极吃光了。 */
        NO_ANODE,
        /** 镀满了。 */
        COATED,
        /** 一排槽要的电压超过母线，通不过电。 */
        TOO_MANY_VOLTS,
        /** 铝槽缺氧化铝，阳极效应。 */
        STARVED,
        /** 电流太小，熔盐化不开。 */
        COLD,
        /** 溶液里的铜铁没除净，光冒气不出锌。 */
        POISONED,
        /** 一开头就缺东西。 */
        NOT_READY
    }

    /** 怎么通电。rated 是额定电流，A；ratio 是电网给得出几成；cells 是一排几块；liquorK 是溶液凉下去会到几度，lossWattsPerK 是缸每热 1 K 散多少瓦，ambientK 是周围。 */
    public record Setup(double rated, double ratio, int cells, double liquorK, double lossWattsPerK, double ambientK) {}

    /**
     * 某一刻。
     *
     * @param amperes  每只小槽里的电流
     * @param volts    一整排两端要的电压；useful 是其中真用来分解的
     * @param kelvin   槽（或者那缸液）几度
     * @param strength 载流的浓度，{@link ElectrolyticCell#strength}
     * @param anodeMol 阳极还剩多少
     * @param madeMol  从此刻起出了多少产品：金属、镀层、纯烧碱，或者氢气
     */
    public record Moment(int second, double amperes, double volts, double useful, double kelvin, double strength, double anodeMol, double madeMol) {}

    /** end 是停下来的缘由，seconds 是多久以后；hottest 是一路上最热到几度，boiled 是烧开过。 */
    public record Plan(List<Moment> moments, End end, int seconds, double hottestK, boolean boiled) {
        public Moment now() {
            return moments.getFirst();
        }

        public Moment last() {
            return moments.getLast();
        }

        /** 走稳以后每分钟出多少，mol。 */
        public double perMinute() {
            return seconds <= 0 ? 0 : last().madeMol * 60 / seconds;
        }
    }

    /** 推这么久还没停，就当一直转得下去，秒：一个钟头。 */
    public static final int HORIZON = 3600;
    private static final int POINTS = 60;

    /** 一整排此刻的电流：电压够不够、给不给得出，和真的一排一样算。 */
    public static SeriesCellGroup group(ElectrolyticCell cell, Solution electrolyte, Setup setup) {
        int tanks = Math.max(1, setup.cells) * cell.tanks();
        return new SeriesCellGroup(cell.volts(electrolyte, setup.rated) / cell.tanks(), tanks, setup.rated);
    }

    public static Plan plan(ElectrolyticCell now, Solution liquor, Setup setup) {
        ElectrolyticCell cell = now.copy();
        Solution electrolyte = liquor;
        List<Moment> moments = new ArrayList<>();
        double made = 0, hottest = cell.molten() ? cell.temperatureK() : electrolyte.temperatureK(), start = product(cell);
        boolean boiled = false, ever = false;
        End end = End.GOES_ON;
        int second = 0;
        for (; second <= HORIZON; second++) {
            boolean ready = cell.ready(electrolyte);
            SeriesCellGroup group = group(cell, electrolyte, setup);
            double amperes = ready ? group.cellAmperes(setup.ratio) : 0;
            if (second % (HORIZON / POINTS) == 0) moments.add(moment(second, cell, electrolyte, setup, group, amperes, made));
            if (!ready) end = second == 0 ? End.NOT_READY : why(cell);
            else if (!group.runs()) end = cell.process() == Electrolysis.Process.HALL_HEROULT && Electrolysis.anodeEffect(cell.bath()) ? End.STARVED : End.TOO_MANY_VOLTS; // thirty volts a pot
            if (end != End.GOES_ON || second == HORIZON) break;
            ElectrolyticCell.Second step = cell.second(electrolyte, amperes, amperes / setup.rated, setup.rated, setup.ambientK);
            ever |= step.made();
            if (cell.molten()) {
                hottest = Math.max(hottest, cell.temperatureK());
                if (step.starved()) end = End.STARVED;
                else if (!step.made() && Math.abs(Electrolysis.potTemperature(cell.process(), cell.temperatureK(), amperes / setup.rated, setup.ambientK) - cell.temperatureK()) < 0.01) {
                    end = ever ? why(cell) : End.COLD;
                }
            } else {
                electrolyte = step.electrolyte().atTemperature(Solutions.cooled(step.electrolyte(), setup.lossWattsPerK, setup.liquorK)); // the vat cools by itself, as VesselBlockEntity has it
                hottest = Math.max(hottest, step.electrolyte().temperatureK());
                boiled |= step.electrolyte().temperatureK() >= Solutions.BOILING_K - 1e-6;
                if (!step.made()) end = cell.process() == Electrolysis.Process.ZINC_WINNING && Electrolysis.zincPoisoned(electrolyte) ? End.POISONED : why(cell);
            }
            start -= gas(cell, step);
            made = product(cell) - start;
        }
        second = Math.min(second, HORIZON);
        if (moments.getLast().second != second) moments.add(moment(second, cell, electrolyte, setup, group(cell, electrolyte, setup), 0, made));
        return new Plan(moments, end, second, hottest, boiled);
    }

    private static End why(ElectrolyticCell cell) {
        if (cell.process() == null) return cell.plated() >= Plating.COAT_MOL - 1e-9 ? End.COATED : End.SPENT;
        boolean eats = cell.process() == Electrolysis.Process.COPPER_REFINING || cell.process() == Electrolysis.Process.HALL_HEROULT;
        return eats && cell.anode().totalMoles() <= 1e-6 ? End.NO_ANODE : End.SPENT;
    }

    private static double product(ElectrolyticCell cell) {
        return cell.deposit().totalMoles() + cell.caustic() + cell.plated();
    }

    /** 电解水、隔膜槽出的东西在气里、在液里，数氢气。 */
    private static double gas(ElectrolyticCell cell, ElectrolyticCell.Second step) {
        return cell.process() == Electrolysis.Process.WATER_SPLITTING || cell.process() == Electrolysis.Process.DIAPHRAGM ? step.cathodeGas().amountOf(com.trtr.chem.TRTRSubstances.HYDROGEN) : 0;
    }

    private static Moment moment(int second, ElectrolyticCell cell, Solution electrolyte, Setup setup, SeriesCellGroup group, double amperes, double made) {
        return new Moment(second, amperes, group.stackVolts(), cell.decompositionVolts() * Math.max(1, setup.cells), cell.molten() ? cell.temperatureK() : electrolyte.temperatureK(),
                cell.strength(electrolyte), cell.anode().totalMoles(), made);
    }

    private CellTrial() {}
}
