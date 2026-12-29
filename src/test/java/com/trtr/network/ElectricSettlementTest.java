package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 电网结算（docs/018 电）：直流单电压、I²R 线损、串联槽组。只有规则，电气方块由后续模块实现。 */
class ElectricSettlementTest {
    private static final class Part implements ElectricNode, EnergyBuffer {
        double generation;
        double demand;
        double ohm;
        double capacity;
        double stored;
        double ratio = -1;
        double amperes = -1;

        static Part generator(double watts) {
            Part part = new Part();
            part.generation = watts;
            return part;
        }

        static Part load(double watts) {
            Part part = new Part();
            part.demand = watts;
            return part;
        }

        static Part wire(double ohm) {
            Part part = new Part();
            part.ohm = ohm;
            return part;
        }

        static Part battery(double capacity, double stored) {
            Part part = new Part();
            part.capacity = capacity;
            part.stored = stored;
            return part;
        }

        @Override public double resistanceOhm() { return ohm; }
        @Override public double generationWatts() { return generation; }
        @Override public double demandWatts() { return demand; }
        @Override public EnergyBuffer battery() { return capacity > 0 ? this : null; }
        @Override public double storedJoules() { return stored; }
        @Override public double capacityJoules() { return capacity; }
        @Override public void setStoredJoules(double joules) { stored = joules; }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            this.ratio = ratio;
            this.amperes = amperes;
        }
    }

    private final NetworkGraph<Integer, Part, String> graph = new NetworkGraph<>();
    private int next;

    private int add(Part part, int... neighbours) {
        Map<Integer, String> links = new HashMap<>();
        for (int neighbour : neighbours) links.put(neighbour, "wire");
        graph.add(next, part, links);
        return next++;
    }

    private ElectricSettlement.Result settle() {
        return ElectricSettlement.settle(graph, graph.component(0));
    }

    @Test
    void constantsFromTheDesign() {
        assertEquals(110, ElectricSettlement.BUS_VOLTS);
        assertEquals(0.85, ElectricSettlement.GENERATOR_EFFICIENCY);
        assertEquals(0.85, ElectricSettlement.MOTOR_EFFICIENCY);
        assertEquals(0.75, ElectricSettlement.BATTERY_EFFICIENCY);
        assertEquals(0.05, ElectricSettlement.BUSBAR_FACTOR);
        assertEquals(850, ElectricNode.Motor.shaftWatts(1000));
        ElectricNode.Generator dynamo = () -> 1000;
        assertEquals(850, dynamo.generationWatts());
    }

    @Test
    void resistanceIsLengthTimesMaterialTimesSection() {
        assertEquals(0.5, ElectricSettlement.segmentResistance(10, 1.0, 0.05), 1e-12);
        // Aluminium at 1.6 times copper; a busbar is a twentieth of a wire.
        assertEquals(10 * 1.6 * 0.05 * ElectricSettlement.BUSBAR_FACTOR,
                ElectricSettlement.segmentResistance(10, 1.6, 0.05 * ElectricSettlement.BUSBAR_FACTOR), 1e-12);
        assertEquals(10, ElectricSettlement.amperes(1100), 1e-12);
        assertEquals(50, ElectricSettlement.lineLoss(10, 0.5), 1e-12);
    }

    @Test
    void lineLossIsCurrentSquaredTimesResistance() {
        int dynamo = add(Part.generator(2000));
        int wire1 = add(Part.wire(0.2), dynamo);
        int wire2 = add(Part.wire(0.3), wire1);
        int lamp = add(Part.load(1100), wire2);
        ElectricSettlement.Result result = settle();
        // 10 A through 0.5 ohm
        assertEquals(50, result.lineLoss(), 1e-9);
        assertEquals(1.0, result.ratio());
        assertEquals(1100, result.delivered(), 1e-9);
        assertFalse(result.overloaded());
        assertEquals(10, graph.node(wire1).amperes, 1e-9);
        assertEquals(10, graph.node(lamp).amperes, 1e-9);
    }

    @Test
    void currentsAddUpOnASharedSegment() {
        int dynamo = add(Part.generator(5000));
        int trunk = add(Part.wire(0.1), dynamo);
        int branchA = add(Part.wire(0.1), trunk);
        int branchB = add(Part.wire(0.1), trunk);
        add(Part.load(1100), branchA);
        add(Part.load(2200), branchB);
        ElectricSettlement.Result result = settle();
        // trunk 30 A, branches 10 A and 20 A
        assertEquals(30 * 30 * 0.1 + 10 * 10 * 0.1 + 20 * 20 * 0.1, result.lineLoss(), 1e-9);
        assertEquals(30, graph.node(trunk).amperes, 1e-9);
    }

    @Test
    void shortSupplyScalesEveryLoadByTheSameRatio() {
        int dynamo = add(Part.generator(1000));
        int wire = add(Part.wire(1.0), dynamo);
        int cell = add(Part.load(1100), wire);
        ElectricSettlement.Result result = settle();
        double ratio = result.ratio();
        assertTrue(ratio > 0 && ratio < 1);
        assertTrue(result.overloaded());
        // At the reduced current the books balance: delivered + loss = generated.
        assertEquals(1000, result.delivered() + result.lineLoss(), 1e-6);
        assertEquals(10 * ratio, graph.node(cell).amperes, 1e-9);
        assertEquals(result.lineLoss(), ElectricSettlement.lineLoss(10 * ratio, 1.0), 1e-9);
        // No stall threshold on the grid: lamps only dim.
        graph.node(dynamo).generation = 100;
        assertTrue(settle().ratio() > 0 && settle().ratio() < 0.1);
    }

    @Test
    void theRatioFormula() {
        assertEquals(1.0, ElectricSettlement.ratio(1200, 1100, 50));
        assertEquals(0.5, ElectricSettlement.ratio(550, 1100, 0), 1e-12);
        assertEquals(0.0, ElectricSettlement.ratio(0, 1100, 50));
        double ratio = ElectricSettlement.ratio(1100, 1100, 100);
        assertEquals(1100, ratio * 1100 + ratio * ratio * 100, 1e-9);
    }

    @Test
    void batteriesChargeAtSeventyFivePercentAndCoverShortfalls() {
        Part dynamo = Part.generator(1500);
        Part battery = Part.battery(10_000, 0);
        int source = add(dynamo);
        int bank = add(battery, source);
        add(Part.load(1100), bank);
        ElectricSettlement.Result charging = settle();
        assertEquals(1.0, charging.ratio());
        assertEquals(-400, charging.battery(), 1e-9);
        assertEquals(300, battery.stored, 1e-9);

        dynamo.generation = 900;
        ElectricSettlement.Result discharging = settle();
        assertEquals(1.0, discharging.ratio());
        assertEquals(200, discharging.battery(), 1e-9);
        assertEquals(100, battery.stored, 1e-9);

        // 900 + the last 100 J against 1100 W
        assertEquals(1000.0 / 1100, settle().ratio(), 1e-9);
        assertEquals(0, battery.stored, 1e-9);
    }

    @Test
    void aSeriesCellGroupShouldFillTheBusVoltage() {
        // Copper refining cells at 0.3 V would need hundreds; chlor-alkali cells at 4.4 V need 25.
        assertEquals(25, SeriesCellGroup.idealCount(4.4));
        assertEquals(22, SeriesCellGroup.idealCount(5.0));
        assertEquals(366, SeriesCellGroup.idealCount(0.3));

        SeriesCellGroup ideal = new SeriesCellGroup(4.4, 25, 100);
        assertTrue(ideal.runs());
        assertEquals(110, ideal.stackVolts(), 1e-9);
        assertEquals(11_000, ideal.demandWatts(), 1e-9);
        assertEquals(1.0, ideal.usefulFraction(), 1e-9);
        assertEquals(0, ideal.wastedWatts(), 1e-6);

        // Too few cells: the same current is drawn, the rest of the voltage is burnt in the resistor.
        SeriesCellGroup few = new SeriesCellGroup(4.4, 10, 100);
        assertEquals(11_000, few.demandWatts(), 1e-9);
        assertEquals(0.4, few.usefulFraction(), 1e-9);
        assertEquals(6600, few.wastedWatts(), 1e-6);

        // Too many: not enough voltage, no current, no product.
        SeriesCellGroup many = new SeriesCellGroup(4.4, 26, 100);
        assertFalse(many.runs());
        assertEquals(0, many.demandWatts());
        assertEquals(0, many.cellAmperes(1.0));

        // A weak grid lowers the current, and the output with it.
        assertEquals(60, ideal.cellAmperes(0.6), 1e-9);
    }

    @Test
    void aCellGroupDrawsItsDemandFromTheGrid() {
        SeriesCellGroup cells = new SeriesCellGroup(5.0, 22, 20);
        ElectricNode.CellGroup group = () -> cells;
        assertEquals(2200, group.demandWatts(), 1e-9);
        assertEquals(0, group.resistanceOhm());
    }
}
