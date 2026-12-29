package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 机械网络结算（docs/018 机械动力 模型）。 */
class PowerSettlementTest {
    /** A test node: a source, a load, a transmission part or a flywheel. */
    private static final class Part implements PowerNode, EnergyBuffer {
        double supply;
        double demand;
        double loss;
        double capacity;
        double stored;
        double ratio = -1;

        static Part source(double watts) {
            Part part = new Part();
            part.supply = watts;
            return part;
        }

        static Part load(double watts) {
            Part part = new Part();
            part.demand = watts;
            return part;
        }

        static Part shaft(double loss) {
            Part part = new Part();
            part.loss = loss;
            return part;
        }

        static Part flywheel(double stored) {
            Part part = new Part();
            part.capacity = PowerSettlement.FLYWHEEL_JOULES;
            part.stored = stored;
            return part;
        }

        @Override public double supplyWatts() { return supply; }
        @Override public double demandWatts() { return demand; }
        @Override public double loss() { return loss; }
        @Override public EnergyBuffer buffer() { return capacity > 0 ? this : null; }
        @Override public void settled(PowerSettlement.Result result) { ratio = result.ratio(); }
        @Override public double storedJoules() { return stored; }
        @Override public double capacityJoules() { return capacity; }
        @Override public void setStoredJoules(double joules) { stored = joules; }
    }

    private enum Link implements PowerLink {
        DIRECT(0), BELT(PowerSettlement.BELT_LOSS);

        private final double loss;

        Link(double loss) { this.loss = loss; }

        @Override public double loss() { return loss; }
    }

    private final NetworkGraph<Integer, Part, Link> graph = new NetworkGraph<>();
    private int next;

    /** Append a part linked to the given earlier parts and return its key. */
    private int add(Part part, int... neighbours) {
        Map<Integer, Link> links = new HashMap<>();
        for (int neighbour : neighbours) links.put(neighbour, Link.DIRECT);
        graph.add(next, part, links);
        return next++;
    }

    private PowerSettlement.Result settle() {
        return PowerSettlement.settle(graph, graph.component(0));
    }

    @Test
    void ratioFollowsTheDesignRule() {
        assertEquals(1.0, PowerSettlement.ratio(400, 300));
        assertEquals(1.0, PowerSettlement.ratio(400, 400));
        assertEquals(0.5, PowerSettlement.ratio(200, 400), 1e-12);
        assertEquals(0.3, PowerSettlement.ratio(120, 400), 1e-12);
        assertEquals(0.0, PowerSettlement.ratio(119, 400)); // below 30 %: everything stops
        assertEquals(0.0, PowerSettlement.ratio(0, 400));
        assertEquals(1.0, PowerSettlement.ratio(75, 0)); // nothing to drive: the source spins freely
    }

    @Test
    void transmissionLossTable() {
        assertEquals(0.01, PowerSettlement.WOODEN_SHAFT_LOSS);
        assertEquals(0.003, PowerSettlement.IRON_SHAFT_LOSS);
        assertEquals(0.03, PowerSettlement.GEARBOX_LOSS);
        assertEquals(0.05, PowerSettlement.BELT_LOSS);
        assertEquals(8, PowerSettlement.BELT_SPAN);
        assertEquals(20_000, PowerSettlement.FLYWHEEL_JOULES);
        assertEquals(0.3, PowerSettlement.STOP_RATIO);
        // 20 blocks of wooden shaft lose 18 %; the same run in iron loses 6 %.
        double[] wooden = new double[20];
        double[] iron = new double[20];
        java.util.Arrays.fill(wooden, PowerSettlement.WOODEN_SHAFT_LOSS);
        java.util.Arrays.fill(iron, PowerSettlement.IRON_SHAFT_LOSS);
        assertEquals(0.818, PowerSettlement.efficiency(wooden), 0.001);
        assertEquals(0.942, PowerSettlement.efficiency(iron), 0.001);
    }

    @Test
    void enoughPowerRunsEveryLoadAtRatedSpeed() {
        int wheel = add(Part.source(400));
        int shaft1 = add(Part.shaft(0.01), wheel);
        int shaft2 = add(Part.shaft(0.01), shaft1);
        int box = add(Part.shaft(0.03), shaft2);
        add(Part.load(150), box);
        add(Part.load(150), box);
        PowerSettlement.Result result = settle();
        assertEquals(1.0, result.ratio());
        assertEquals(400, result.supply());
        assertEquals(300, result.ratedDemand());
        double efficiency = 0.99 * 0.99 * 0.97;
        assertEquals(300 / efficiency, result.grossDemand(), 1e-6);
        assertEquals(300 / efficiency - 300, result.lossWatts(), 1e-6);
        assertFalse(result.overloaded());
        for (int key = 0; key < next; key++) assertEquals(1.0, graph.node(key).ratio);
    }

    @Test
    void overloadSlowsEveryLoadAlikeAndBelowThirtyPercentStops() {
        int crank = add(Part.source(75));
        int first = add(Part.load(150), crank);
        PowerSettlement.Result slowed = settle();
        assertEquals(0.5, slowed.ratio(), 1e-12);
        assertTrue(slowed.overloaded());
        assertEquals(0.5, graph.node(first).ratio, 1e-12);

        int second = add(Part.load(150), crank);
        PowerSettlement.Result stopped = settle();
        assertEquals(0.0, stopped.ratio()); // 75 / 300 = 25 %
        assertEquals(0.0, graph.node(first).ratio);
        assertEquals(0.0, graph.node(second).ratio);
        assertEquals(0.0, graph.node(crank).ratio);
    }

    @Test
    void lossesCountAlongThePathFromTheNearestSource() {
        // far wheel - 10 shafts - load - 1 shaft - near wheel: the load is fed through the short side.
        int far = add(Part.source(200));
        int last = far;
        for (int i = 0; i < 10; i++) last = add(Part.shaft(0.01), last);
        int load = add(Part.load(300), last);
        int shaft = add(Part.shaft(0.01), load);
        add(Part.source(200), shaft);
        PowerSettlement.Result result = settle();
        assertEquals(300 / 0.99, result.grossDemand(), 1e-6);
        assertEquals(1.0, result.ratio());
    }

    @Test
    void lossesCanTipANetworkIntoOverload() {
        int wheel = add(Part.source(400));
        int last = wheel;
        for (int i = 0; i < 30; i++) last = add(Part.shaft(PowerSettlement.WOODEN_SHAFT_LOSS), last);
        add(Part.load(300), last);
        PowerSettlement.Result result = settle();
        // 0.99^30 = 0.74: the load would need 405.6 W at the wheel.
        assertEquals(400 * Math.pow(0.99, 30) / 300, result.ratio(), 1e-9);
        assertTrue(result.ratio() < 1 && result.ratio() > 0.98);
    }

    @Test
    void aBeltCostsFivePercent() {
        Part load = Part.load(379);
        graph.add(0, Part.source(400), Map.of());
        graph.add(1, load, Map.of(0, Link.BELT));
        assertEquals(1.0, settle().ratio()); // 380 / 0.95 = 400 is the most this belt delivers
        load.demand = 381;
        assertEquals(400 * 0.95 / 381, settle().ratio(), 1e-9);
    }

    @Test
    void aNetworkWithoutSourcesOrWithoutLoads() {
        int load = add(Part.load(150));
        assertEquals(0.0, settle().ratio());
        assertEquals(0.0, graph.node(load).ratio);
        graph.clear();
        next = 0;
        add(Part.source(400));
        assertEquals(1.0, settle().ratio());
    }

    @Test
    void flywheelStoresSurplusAndCoversShortfalls() {
        Part wheel = Part.source(400);
        Part hammer = Part.load(300);
        Part flywheel = Part.flywheel(0);
        int source = add(wheel);
        int buffer = add(flywheel, source);
        add(hammer, buffer);
        PowerSettlement.Result charging = settle();
        assertEquals(1.0, charging.ratio());
        assertEquals(-100, charging.bufferWatts(), 1e-9);
        assertEquals(100, flywheel.stored, 1e-9);

        // The water fails: the flywheel carries the hammer on.
        wheel.supply = 0;
        PowerSettlement.Result coasting = settle();
        assertEquals(100.0 / 300, coasting.ratio(), 1e-9);
        assertEquals(0, flywheel.stored, 1e-9);
        assertEquals(0.0, settle().ratio());

        // A full flywheel takes no more.
        wheel.supply = 400;
        flywheel.stored = PowerSettlement.FLYWHEEL_JOULES - 30;
        assertEquals(-30, settle().bufferWatts(), 1e-9);
        assertEquals(PowerSettlement.FLYWHEEL_JOULES, flywheel.stored, 1e-9);
        assertEquals(0, settle().bufferWatts(), 1e-9);

        // A short overload is bridged at full speed.
        hammer.demand = 600;
        PowerSettlement.Result bridged = settle();
        assertEquals(1.0, bridged.ratio());
        assertEquals(200, bridged.bufferWatts(), 1e-9);
        assertEquals(PowerSettlement.FLYWHEEL_JOULES - 200, flywheel.stored, 1e-9);
    }

    @Test
    void aFlywheelIsNotDrainedForANetworkThatWouldStopAnyway() {
        Part flywheel = Part.flywheel(50);
        int source = add(Part.source(10));
        int buffer = add(flywheel, source);
        add(Part.load(300), buffer);
        assertEquals(0.0, settle().ratio()); // (10 + 50) / 300 = 20 %
        assertEquals(50, flywheel.stored, 1e-9);
    }
}
