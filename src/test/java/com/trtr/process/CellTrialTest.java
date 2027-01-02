package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.CellTrial.End;
import com.trtr.process.CellTrial.Plan;
import com.trtr.process.CellTrial.Setup;
import com.trtr.process.Electrolysis.Process;
import org.junit.jupiter.api.Test;

/** 电解槽的试算：电流、槽温、浓度、极板互相牵着走，说多久以后停、为什么停，照着真通电都兑现。 */
class CellTrialTest {
    private static Setup at(double amperes, int cells) {
        return new Setup(amperes, 1, cells, 293, CellVoltage.CELL_W_PER_K, 293);
    }

    /** 缸里盘着冷却水管，一千安也不至于把盐水煮开。 */
    private static Setup cooled(double amperes, int cells) {
        return new Setup(amperes, 1, cells, 293, 1500, 293);
    }

    private static Solution liquor(double molPerL, com.trtr.chem.Substance salt) {
        return Solution.of(8000, salt, 8 * molPerL).atTemperature(293);
    }

    /** 像真的那样通电：一排槽照电压够不够分电流，槽走一秒，那缸液自己凉一秒。返回停下来是第几秒。 */
    private static int run(ElectrolyticCell cell, Solution[] liquor, Setup setup) {
        int second = 0;
        for (; second < CellTrial.HORIZON && cell.ready(liquor[0]); second++) {
            double volts = cell.volts(liquor[0], setup.rated()) * setup.cells();
            if (volts > 110) break;
            double amperes = setup.rated() * setup.ratio();
            liquor[0] = cell.second(liquor[0], amperes, amperes / setup.rated(), setup.rated(), setup.ambientK()).electrolyte();
            liquor[0] = liquor[0].atTemperature(Solutions.cooled(liquor[0], setup.lossWattsPerK(), setup.liquorK()));
        }
        return second;
    }

    @Test
    void currentHeatStrengthAndPlatesPullOnEachOther() {
        // Brine: more current heats it more and is done sooner; weaker brine needs more volts than the line has.
        ElectrolyticCell brine = new ElectrolyticCell(Process.DIAPHRAGM, 1);
        Solution strong = liquor(5, FluidSubstances.SODIUM_CHLORIDE);
        Plan gentle = CellTrial.plan(brine, strong, at(300, 20)), hard = CellTrial.plan(brine, strong, at(1000, 20));
        // Joule: the same brine, the same minute, so the two warm up as the squares of their currents.
        double slow = gentle.moments().get(1).kelvin() - 293, fast = hard.moments().get(1).kelvin() - 293;
        assertEquals(Math.pow(1000 / 300.0, 2), fast / slow, 0.05, hard + " " + gentle);
        // Ohm: what is over and above the parting of the salt goes as the current.
        assertEquals(1000 / 300.0, (hard.now().volts() - hard.now().useful()) / (gentle.now().volts() - gentle.now().useful()), 1e-9, hard + " " + gentle);
        assertEquals(End.GOES_ON, gentle.end());
        assertEquals(End.SPENT, hard.end());
        assertEquals(End.TOO_MANY_VOLTS, CellTrial.plan(brine, liquor(1, FluidSubstances.SODIUM_CHLORIDE), at(1000, 20)).end());
        assertEquals(End.GOES_ON, CellTrial.plan(brine, liquor(1, FluidSubstances.SODIUM_CHLORIDE), at(100, 20)).end(), "but less current gets through");
        Solution[] vat = {strong};
        assertEquals(hard.seconds(), run(brine.copy(), vat, at(1000, 20)));
        assertEquals(hard.last().kelvin(), vat[0].temperatureK(), 1e-9);
        assertEquals(0, brine.caustic() + brine.deposit().totalMoles(), 1e-12, "asking does not run it");

        // Mercury: kept cool, as the brine weakens the same row climbs towards the line, and over it if it is a long one.
        ElectrolyticCell mercury = new ElectrolyticCell(Process.MERCURY_CELL, 1);
        mercury.setMercury(10);
        Plan row = CellTrial.plan(mercury, strong, cooled(1000, 20)), longer = CellTrial.plan(mercury, strong, cooled(1000, 24));
        assertTrue(row.end() == End.SPENT && row.last().strength() < row.now().strength(), row.toString());
        // and the resistance as one over the strength of the brine
        assertEquals((row.now().volts() - row.now().useful()) * row.now().strength(), (row.last().volts() - row.last().useful()) * row.last().strength(), 1e-6, row.toString());
        assertTrue(longer.end() == End.TOO_MANY_VOLTS && longer.seconds() > 60 && longer.seconds() < row.seconds(), longer.toString());
        assertEquals(longer.seconds(), run(mercury.copy(), new Solution[] {strong}, cooled(1000, 24)));

        // The aluminium pot: it has to warm up first, half its current never melts it, and it runs out of alumina or of anode, whichever goes first.
        ElectrolyticCell pot = new ElectrolyticCell(Process.HALL_HEROULT, 1);
        pot.setBath(Mixture.of(293, ElectricSubstances.CRYOLITE, 40).plus(ElectricSubstances.ALUMINA, 3));
        pot.setAnode(Mixture.of(293, TRTRSubstances.CARBON, 40));
        assertEquals(End.COLD, CellTrial.plan(pot, Solution.EMPTY, new Setup(1000, .3, 20, 293, CellVoltage.CELL_W_PER_K, 293)).end());
        assertEquals(End.STARVED, CellTrial.plan(pot, Solution.EMPTY, at(1000, 20)).end());
        pot.setAnode(Mixture.of(293, TRTRSubstances.CARBON, .5));
        assertEquals(End.NO_ANODE, CellTrial.plan(pot, Solution.EMPTY, at(1000, 20)).end());
    }
}
