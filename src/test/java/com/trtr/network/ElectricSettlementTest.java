package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 电网结算（docs/018 电）：直流单电压、I²R 线损、串联槽组。 */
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

    /** A machine with a shaft: takes what it lacks for the coming second, and never more than the shaft gives. */
    /** 一台大负载挂在两块电池上：电池给得出多少就多少，满的那块多出，账两边对得上。 */
    @Test
    void aBatteryGivesNoMoreThanItsPlatesAllow() {
        double full = com.trtr.process.ElectricSources.leadAcidDischargeWatts(1), low = com.trtr.process.ElectricSources.leadAcidDischargeWatts(0.1);
        assertTrue(low > 0 && low < 0.5 * full, "a nearly flat cell is weaker: " + low + " of " + full);
        double[] held = {com.trtr.process.ElectricSources.LEAD_ACID_JOULES, 0.1 * com.trtr.process.ElectricSources.LEAD_ACID_JOULES};
        NetworkGraph<Integer, ElectricNode, String> graph = new NetworkGraph<>();
        for (int k = 0; k < 2; k++) {
            int at = k;
            EnergyBuffer cell = new EnergyBuffer() {
                @Override public double storedJoules() { return held[at]; }
                @Override public double capacityJoules() { return com.trtr.process.ElectricSources.LEAD_ACID_JOULES; }
                @Override public void setStoredJoules(double joules) { held[at] = joules; }
                @Override public double dischargeWatts() { return com.trtr.process.ElectricSources.leadAcidDischargeWatts(held[at] / capacityJoules()); }
            };
            graph.add(k, new ElectricNode() {
                @Override public EnergyBuffer battery() { return cell; }
            }, java.util.Map.of());
        }
        double[] served = new double[1];
        graph.add(2, new ElectricNode() {
            @Override public double demandWatts() { return 4 * full; }
            @Override public void settled(ElectricSettlement.Result result, double ratio, double amperes) { served[0] = 4 * full * ratio; }
        }, java.util.Map.of(0, "wire", 1, "wire"));
        double before = held[0] + held[1];
        ElectricSettlement.Result result = ElectricSettlement.settle(graph, graph.component(2));
        assertEquals(full + low, served[0] + result.lineLoss(), 1e-6);
        assertEquals(served[0] + result.lineLoss(), before - held[0] - held[1], 1e-6);
    }

    private static final class Machine implements ElectricNode {
        final double shaft;
        final Unspent rotor = new Unspent();
        double wanted, taken, sent;

        Machine(double shaft) {
            this.shaft = shaft;
        }

        void turn() {
            double asked = Math.min(shaft, rotor.lacking(wanted, 100));
            taken += asked;
            rotor.take(asked);
        }

        @Override public double generationWatts() { return rotor.joules(); }

        @Override
        public void supplied(double watts) {
            sent += watts;
            rotor.give(watts);
        }
    }

    @Test
    void whatTheShaftsGiveIsExactlyWhatIsUsedLostStoredOrStillTurning() {
        NetworkGraph<Integer, ElectricNode, String> grid = new NetworkGraph<>();
        Machine weak = new Machine(600), strong = new Machine(20_000);
        Part lamp = Part.load(0), wire = Part.wire(0.05), battery = Part.battery(50_000, 20_000);
        grid.add(0, weak, Map.of());
        grid.add(1, strong, Map.of(0, "wire"));
        grid.add(2, battery, Map.of(1, "wire"));
        grid.add(3, wire, Map.of(2, "wire"));
        grid.add(4, lamp, Map.of(3, "wire"));
        java.util.Random random = new java.util.Random(3);
        double used = 0, lost = 0, charged = 0, before = battery.stored;
        for (int second = 0; second < 3000; second++) {
            if (second % 40 == 0) lamp.demand = random.nextInt(4) == 0 ? 0 : 4000 * random.nextDouble();
            weak.turn();
            strong.turn();
            ElectricSettlement.Result result = ElectricSettlement.settle(grid, grid.component(0));
            used += result.delivered();
            lost += result.lineLoss();
            charged -= result.battery();
            double wanted = result.demand() * 1.02;
            weak.wanted = wanted * weak.shaft / (weak.shaft + strong.shaft);
            strong.wanted = wanted * strong.shaft / (weak.shaft + strong.shaft);
            if (second % 40 > 2) assertEquals(1, result.ratio(), 1e-9, "the two carry it between them");
        }
        double made = weak.taken + strong.taken, turning = weak.rotor.joules() + strong.rotor.joules();
        assertEquals(made, weak.sent + strong.sent + turning, 1e-3);
        assertEquals(made, used + lost + charged + turning, 1e-3, "nothing vanishes and nothing comes from nowhere");
        assertTrue(battery.stored - before <= Math.max(0, charged) + 1e-6, "a battery gives back no more than went in");
        assertTrue(weak.sent > 0 && strong.sent > 5 * weak.sent, "each by what it can: " + weak.sent + " and " + strong.sent);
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
}
