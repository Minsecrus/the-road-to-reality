package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import com.trtr.process.Shafting;
import org.junit.jupiter.api.Test;

/** 机械网络结算（docs/018 机械动力）：一根轴一份转速，能量不多不少，齿轮拿转速换扭矩，皮带过载打滑。 */
class PowerSettlementTest {
    /** A test part: a source, a load, a transmission part, a flywheel. */
    private static final class Part implements PowerNode {
        TorqueCurve drive;
        TorqueCurve load;
        double rated = Shafting.MILL;
        double loss;
        double inertia = Shafting.WOODEN_SHAFT_INERTIA;
        double speed;
        /** A gearbox: the faces towards these keys turn this many times faster than its own shaft. */
        final Map<Integer, Double> faces = new HashMap<>();
        double heat;
        boolean slipping;
        PowerSettlement.Result result = PowerSettlement.Result.IDLE;

        static Part wheel(double watts) {
            Part part = new Part();
            part.drive = TorqueCurve.prime(watts / Shafting.MILL, Shafting.MILL, 2, 2);
            return part;
        }

        static Part load(double watts) {
            Part part = new Part();
            part.load = TorqueCurve.steady(watts / Shafting.MILL);
            return part;
        }

        @Override public double speed() { return speed; }
        @Override public void spin(double value, double angle) { speed = value; }
        @Override public TorqueCurve drive() { return drive; }
        @Override public TorqueCurve resistance() { return load; }
        @Override public double ratedSpeed() { return rated; }
        @Override public double loss() { return loss; }
        @Override public double inertia() { return inertia; }
        @Override public void settled(PowerSettlement.Result value) { result = value; }

        @Override public void beltRan(double slip, double heatWatts, boolean slips) {
            heat = heatWatts;
            slipping = slips;
        }

        double energy() { return 0.5 * inertia * speed * speed; }
    }

    private enum Link implements PowerLink {
        DIRECT, BELT;

        @Override public boolean belt() { return this == BELT; }
    }

    private final NetworkGraph<Integer, Part, Link> graph = new NetworkGraph<>();
    private int next;

    private int add(Part part, int... neighbours) {
        Map<Integer, Link> links = new HashMap<>();
        for (int neighbour : neighbours) links.put(neighbour, Link.DIRECT);
        graph.add(next, part, links);
        return next++;
    }

    private void settle(int seconds) {
        for (int i = 0; i < seconds; i++) {
            PowerSettlement.settle(graph, graph.component(0), (key, node, other) -> node.faces.getOrDefault(other, 1.0));
        }
    }

    @Test
    void aShaftTurnsWhereTorqueBalancesAndStallsWhenItCannot() {
        Part wheel = Part.wheel(400), hammer = Part.load(300), stamps = Part.load(0);
        int source = add(wheel);
        int shaft = add(new Part(), source);
        add(hammer, shaft);
        add(stamps, shaft);
        settle(30);
        assertEquals(wheel.speed, hammer.speed, 1e-12, "One shaft, one speed");
        assertTrue(hammer.result.ratio() > 1 && hammer.result.ratio() < 1.5, "A little power to spare: a little fast, " + hammer.result.ratio());
        double running = wheel.speed;

        stamps.load = TorqueCurve.steady(300 / Shafting.MILL);
        settle(30);
        assertTrue(wheel.speed > 0 && wheel.speed < 0.8 * running, "More work on the same shaft: slower, " + wheel.result.ratio());
        assertTrue(stamps.result.ratio() == hammer.result.ratio(), "Every machine on it slows alike");

        stamps.load = TorqueCurve.steady(600 / Shafting.MILL);
        settle(30);
        assertTrue(wheel.speed == 0 && wheel.result.stalled(), "Too heavy: it stands still");
        stamps.load = TorqueCurve.steady(350 / Shafting.MILL);
        settle(30);
        assertEquals(0, wheel.speed, "What it could just keep turning it cannot start: " + wheel.result.push() + " against " + wheel.result.hold());
        stamps.load = null;
        settle(30);
        assertEquals(running, wheel.speed, 1e-6, "Take the work off and it starts by itself");
    }

    /** What a part is twisted by is what passes through it: a branch feels its own machine, the trunk all of them; geared down, the torque multiplies. */
    @Test
    void everyPartFeelsWhatPassesThroughIt() {
        Part wheel = Part.wheel(1600), small = Part.load(200), great = Part.load(800), box = new Part(), slow = Part.load(300);
        int source = add(wheel);
        int trunk = add(new Part(), source);
        int fork = add(new Part(), trunk);
        int branch = add(new Part(), fork);
        add(small, branch);
        int limb = add(new Part(), fork);
        add(great, limb);
        box.faces.put(fork, 4.0);
        int gears = add(box, fork);
        int low = add(new Part(), gears);
        add(slow, low);
        settle(200);
        java.util.function.IntToDoubleFunction twist = key -> graph.node(key).result.twist();
        double own = 200 / Shafting.MILL, heavy = 800 / Shafting.MILL, geared = 300 / Shafting.MILL;
        assertEquals(own, twist.applyAsDouble(branch), 0.05 * own, "A branch carries its own machine");
        assertEquals(heavy, twist.applyAsDouble(limb), 0.05 * heavy);
        assertEquals(geared, twist.applyAsDouble(low), 0.05 * geared, "Behind the gears the full torque");
        assertEquals(own + heavy + geared / 4, twist.applyAsDouble(trunk), 0.05 * (own + heavy), "the trunk the sum, the geared one a quarter of its torque");
        assertEquals(wheel.result.torque(), twist.applyAsDouble(source), 0.02 * wheel.result.torque());
        great.load = TorqueCurve.steady(20 * heavy);
        settle(60);
        assertTrue(wheel.speed == 0 && twist.applyAsDouble(limb) > 0.8 * wheel.result.push() && twist.applyAsDouble(limb) <= wheel.result.push() + 1e-6,
                "Stalled, the whole push leans on what blocks it: " + twist.applyAsDouble(limb) + " of " + wheel.result.push());
    }

    @Test
    void gearsTradeSpeedForTorque() {
        // A hand crank against a hoist twice as heavy as it can turn.
        for (int ratio : new int[] {1, 4}) {
            graph.clear();
            next = 0;
            Part crank = Part.wheel(75), box = new Part(), hoist = Part.load(300);
            box.loss = 0.03;
            int source = add(crank);
            int gears = next;
            box.faces.put(source, (double) ratio); // the crank is on the fast side
            add(box, source);
            add(hoist, gears);
            settle(60);
            if (ratio == 1) {
                assertTrue(crank.result.stalled() && hoist.speed == 0, "Direct, it will not budge");
            } else {
                assertEquals(crank.speed, 4 * hoist.speed, 1e-9, "Geared down, the hoist turns four times slower");
                assertTrue(hoist.speed > 0 && hoist.result.torque() > 3 * crank.result.torque(), "with nearly four times the torque");
                assertTrue(hoist.result.watts() < crank.result.watts(), "and never more power");
            }
        }
        // A ring of gears whose two ways round do not agree.
        graph.clear();
        next = 0;
        Part wheel = Part.wheel(400), box = new Part(), other = new Part();
        int a = add(wheel);
        box.faces.put(2, 3.0);
        int b = add(box, a);
        add(other, a, b);
        settle(5);
        assertTrue(wheel.speed == 0 && wheel.result.line().jammed(), "Gears that disagree lock up");
    }

    @Test
    void anOverloadedBeltSlipsAndOnlyWhatIsBehindItStops() {
        Part engine = new Part(), near = Part.load(0), far = Part.load(0), driver = new Part(), driven = new Part();
        engine.drive = TorqueCurve.prime(30_000 / Shafting.LINE, Shafting.LINE, 2, 2);
        near.load = TorqueCurve.steady(5_000 / Shafting.LINE);
        int source = add(engine);
        add(near, source);
        int first = add(driver, source);
        int second = add(driven);
        add(far, second);
        graph.connect(first, second, Link.BELT);
        far.load = TorqueCurve.steady(4_000 / Shafting.LINE);
        settle(60);
        assertTrue(far.speed > 0 && !driver.slipping, "Within its strength the belt carries the load");
        assertTrue(far.speed < near.speed && far.speed > near.speed * (1 - Shafting.CREEP), "creeping a little");
        far.load = TorqueCurve.steady(60_000 / Shafting.LINE);
        settle(60);
        assertTrue(far.speed == 0 && near.speed > 0.8 * Shafting.LINE, "The jammed machine stands, the others run on");
        assertTrue(driver.slipping && driven.slipping && driver.heat > 1000, "The belt slips and heats: " + driver.heat);
    }

    /** Random trees of wheels, flywheels, gears and belts, with the work changing every few seconds: energy in = out + heat + stored. */
    @Test
    void energyBalancesWhateverTheShaftsDo() {
        Random random = new Random(7);
        for (int run = 0; run < 40; run++) {
            graph.clear();
            next = 0;
            int parts = 4 + random.nextInt(12);
            for (int i = 0; i < parts; i++) {
                Part part = switch (random.nextInt(6)) {
                    case 0 -> Part.wheel(200 + random.nextInt(2000));
                    case 1, 2 -> Part.load(50 + random.nextInt(600));
                    default -> new Part();
                };
                if (i == 0) part = Part.wheel(400 + random.nextInt(2000));
                part.inertia = random.nextInt(4) == 0 ? 160 : 0.5 + random.nextInt(8);
                part.loss = random.nextInt(3) == 0 ? 0.03 : 0;
                int key = add(part);
                if (i == 0) continue;
                int onto = random.nextInt(i);
                if (random.nextInt(3) == 0) part.faces.put(onto, 1.0 + random.nextInt(4));
                graph.connect(key, onto, random.nextInt(4) == 0 ? Link.BELT : Link.DIRECT);
            }
            for (int second = 0; second < 60; second++) {
                if (second % 7 == 6) {
                    Part part = graph.node(random.nextInt(parts));
                    if (part.load != null) part.load = TorqueCurve.steady(random.nextInt(400));
                    else if (part.drive != null) part.drive = switch (random.nextInt(4)) {
                        case 0 -> TorqueCurve.steady(0);
                        case 1 -> TorqueCurve.steady(-5); // throttle shut, it drags
                        default -> Part.wheel(random.nextInt(3000)).drive;
                    };
                }
                double before = stored(parts);
                settle(1);
                double given = 0, taken = 0, belts = 0;
                Map<PowerSettlement.Line, Boolean> lines = new java.util.IdentityHashMap<>();
                for (int key = 0; key < parts; key++) {
                    Part part = graph.node(key);
                    lines.put(part.result.line(), true);
                    if (part.drive != null) given += Math.max(0, part.result.watts());
                    if (part.load != null) taken += part.result.watts();
                }
                double heat = 0, through = 0;
                for (PowerSettlement.Line line : lines.keySet()) {
                    heat += line.lossWatts();
                    belts -= line.beltWatts(); // what leaves one shaft and does not reach the other
                    through += line.sourceWatts();
                }
                assertEquals(given, through, 1e-6 * (1 + given));
                assertTrue(heat >= 0 && belts >= -1e-6, "Nothing but heat is lost: " + heat + ", " + belts);
                double scale = 1 + given + before;
                assertEquals(0, (given + before - taken - heat - belts - stored(parts)) / scale, 1e-6, "run " + run + ", second " + second);
            }
        }
    }

    private double stored(int parts) {
        double sum = 0;
        for (int key = 0; key < parts; key++) sum += graph.node(key).energy();
        return sum;
    }

    @Test
    void aFlywheelCarriesAShaftThroughAPauseAndMeshingNeverMakesEnergy() {
        Part wheel = Part.wheel(400), flywheel = new Part(), saw = Part.load(300);
        flywheel.inertia = Shafting.FLYWHEEL_INERTIA;
        int source = add(wheel), heavy = add(flywheel, source);
        int load = add(saw, heavy);
        settle(120);
        double running = saw.speed;
        TorqueCurve water = wheel.drive;
        wheel.drive = null;
        settle(2);
        assertTrue(saw.speed > 0 && saw.speed < running, "The water fails: the flywheel carries the saw on, slowing");
        settle(20);
        assertEquals(0, saw.speed, "until it has given what it had");

        wheel.drive = water;
        settle(120);
        // Cut the saw off, let it stop, and throw it in again.
        graph.disconnect(heavy, load);
        double spinning = flywheel.energy() + wheel.energy();
        saw.speed = 0;
        graph.connect(heavy, load, Link.DIRECT);
        wheel.drive = null;
        saw.load = null;
        settle(1);
        assertEquals(saw.speed, flywheel.speed, 1e-12);
        assertTrue(saw.speed > 0 && stored(3) < spinning, "Thrown in, the turning parts share what they had");
    }
}
