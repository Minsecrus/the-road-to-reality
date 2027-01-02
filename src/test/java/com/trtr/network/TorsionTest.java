package com.trtr.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.process.Oiling;
import com.trtr.process.Fits;
import com.trtr.process.Packing;
import com.trtr.process.Shafting;
import com.trtr.process.SteamRules;
import com.trtr.process.Torsion;
import com.trtr.process.Vibration;
import com.trtr.process.Vibration.Loudness;
import com.trtr.process.Vibration.Sound;
import org.junit.jupiter.api.Test;

/** 轴系共振（docs/018）：临界转速和解析解对得上；飞轮、皮圈、皮带、长短都挪得动它；快快地越过去抖不起来。活塞环、齿、皮带磨多快也在这里。 */
class TorsionTest {
    /** 轴上的一件：惯量、一段轴多硬，和它推不推、吃多少。 */
    private static final class Part implements PowerNode {
        double inertia = Shafting.IRON_SHAFT_INERTIA, stiffness = Shafting.IRON_SHAFT_STIFFNESS, loss = Shafting.IRON_LOSS, speed, watts, load, span = 1, rate, torque, held = Double.NaN;
        double[] pulses = Torsion.STEADY;

        @Override public double speed() { return speed; }
        @Override public void spin(double value, double angle) { speed = Double.isNaN(held) ? value : held; }
        @Override public double inertia() { return inertia; }
        @Override public double stiffness() { return stiffness; }
        @Override public double twistLoss() { return loss; }
        @Override public double[] pulses() { return pulses; }
        @Override public double beltSpan() { return span; }
        @Override public double drag() { return Shafting.IRON_SHAFT_DRAG; }
        /** An engine with its governor set for the speed it is held at. */
        @Override public TorqueCurve drive() { return watts <= 0 ? null : at -> watts / Shafting.LINE * Math.max(0, 20 * (1 - at / aim)); }
        @Override public TorqueCurve resistance() { return load <= 0 ? null : TorqueCurve.steady(load / Shafting.LINE); }
        @Override public void swayed(double rate, double torque) { this.rate = rate; this.torque = torque; }
        double aim = Shafting.LINE;

        double shudder() {
            return Vibration.of(new Fits.Running(Fits.CLEARANCE, 0), Oiling.State.FRESH, 1, 0, speed, rate, 0).level(Sound.SHUDDER);
        }
    }

    private enum Link implements PowerLink {
        DIRECT, BELT;

        @Override public boolean belt() { return this == BELT; }
    }

    private static final class Line {
        final NetworkGraph<Integer, Part, Link> graph = new NetworkGraph<>();
        final Map<Integer, Double> faces = new HashMap<>();
        final List<Part> parts = new java.util.ArrayList<>();

        Part add(Part part, Link link) {
            graph.add(parts.size(), part, parts.isEmpty() ? Map.of() : Map.of(parts.size() - 1, link));
            parts.add(part);
            return part;
        }

        Part add(Part part) {
            return add(part, Link.DIRECT);
        }

        void settle(int seconds) {
            for (int i = 0; i < seconds; i++) PowerSettlement.settle(graph, graph.component(0), (key, node, other) -> faces.getOrDefault(key * 1000 + other, 1.0));
        }

        /** Natural frequencies, twists a minute, as seen from the first part. */
        List<Double> natural() {
            return PowerSettlement.natural(graph, graph.component(0), (key, node, other) -> faces.getOrDefault(key * 1000 + other, 1.0), 1000).stream().map(Shafting::toRpm).toList();
        }

        /** Let it run at that many turns a minute until it swings as it will. */
        double at(double rpm) {
            for (Part part : parts) {
                part.aim = Shafting.rpm(rpm) * 1.05;
                part.speed = Shafting.rpm(rpm);
            }
            settle(60);
            return worst();
        }

        double worst() {
            return parts.stream().mapToDouble(Part::shudder).max().orElse(0);
        }
    }

    private static Part engine() {
        Part engine = new Part();
        engine.watts = 30_000;
        engine.inertia = Shafting.rotor(30_000, Shafting.LINE, 0.5);
        engine.pulses = Torsion.DOUBLE_ACTING;
        return engine;
    }

    private static Part flywheel() {
        Part wheel = new Part();
        wheel.inertia = Shafting.FLYWHEEL_INERTIA;
        wheel.stiffness = Shafting.WOODEN_SHAFT_STIFFNESS;
        wheel.loss = Shafting.WOOD_LOSS;
        return wheel;
    }

    private static Part dynamo() {
        Part dynamo = new Part();
        dynamo.load = 20_000;
        dynamo.inertia = Shafting.rotor(20_000, Shafting.LINE, 0.5);
        return dynamo;
    }

    /** Engine, flywheel, so many lengths of shaft, dynamo. */
    private static Line plant(int shafts, boolean wheelFirst) {
        Line line = new Line();
        line.add(engine());
        if (wheelFirst) line.add(flywheel());
        for (int i = 0; i < shafts; i++) line.add(new Part());
        if (!wheelFirst) line.add(flywheel());
        line.add(dynamo());
        return line;
    }

    @Test
    void theCriticalSpeedIsThatOfTheTextbook() {
        // Two discs on a shaft: ω² = k (1/J₁ + 1/J₂).
        Line two = new Line();
        Part small = new Part(), great = new Part();
        small.inertia = 20;
        great.inertia = 80;
        two.add(small);
        two.add(great);
        double exact = Math.sqrt(Shafting.IRON_SHAFT_STIFFNESS * (1 / 20.0 + 1 / 80.0));
        assertEquals(exact, Shafting.rpm(two.natural().getFirst()), 1e-6 * exact);
        // Three alike: k/J and 3k/J.
        Torsion three = new Torsion(new int[] {-1, 0, 1}, new double[] {2, 2, 2}, new double[] {0, 5000, 5000}, new double[3]);
        assertEquals(List.of(50L, 87L), three.natural(1000).stream().map(Math::round).toList());
        // A disc behind a 3:1 gear counts ninefold, and so does the shaft it sits on.
        Line geared = new Line();
        Part slow = new Part(), box = new Part(), fast = new Part();
        slow.inertia = 180;
        box.inertia = 1e-6;
        box.stiffness = 1e12;
        fast.inertia = 20;
        geared.add(slow);
        geared.add(box);
        geared.add(fast);
        geared.faces.put(1002, 3.0);
        double k = Shafting.IRON_SHAFT_STIFFNESS, first = 2 * k, second = 2 * k * 9, joint = first * second / (first + second);
        assertEquals(Math.sqrt(joint * 2 / 180), Shafting.rpm(geared.natural().getFirst()), 1e-3 * Math.sqrt(joint * 2 / 180));
        assertEquals(Math.PI / 2, Torsion.unevenness(1), 1e-9);
        assertTrue(Torsion.unevenness(0.5) > Torsion.unevenness(1) && Torsion.unevenness(1) > Torsion.unevenness(2) && Torsion.unevenness(3) < 1e-9);
    }

    @Test
    void aLineShuddersAtItsCriticalSpeedAndThereAreWaysRoundIt() {
        Line line = plant(4, true);
        double own = line.natural().getFirst(), critical = own / 2; // a double-acting engine pushes twice a turn
        assertTrue(critical > 90 && critical < 200, "An ordinary line has it among the speeds one would use: " + critical);
        double there = line.at(critical), below = line.at(critical * 0.6), above = line.at(critical * 1.5);
        System.out.printf("critical %.0f r/min: %.1f mm/s there, %.2f at 0.6, %.2f at 1.5%n", critical, there, below, above);
        assertTrue(Loudness.of(there) == Loudness.VIOLENT && below < there / 5 && above < there / 5, there + " against " + below + " and " + above);
        for (int shafts : new int[] {2, 3, 4, 6, 9}) {
            Line each = plant(shafts, true);
            double speed = each.natural().getFirst() / 2, level = each.at(speed);
            System.out.printf("%d lengths: critical %.0f r/min, %.1f mm/s, %.0f N·m to and fro; at 150 r/min %.1f mm/s%n", shafts, speed, level, each.parts.stream().mapToDouble(part -> part.torque).max().orElse(0), plant(shafts, true).at(150));
        }
        line.at(critical);
        assertTrue(line.parts.stream().mapToDouble(part -> part.torque).max().orElse(0) > 30_000 / Shafting.LINE, "The shaft is wrung to and fro by more than it carries");

        // Turbines and water wheels push evenly.
        Line even = plant(4, true);
        even.parts.getFirst().pulses = Torsion.STEADY;
        assertEquals(0, even.at(critical), 1e-9);

        // A longer line swings slower, rubber in one flange slower still, and it swallows what is left.
        assertTrue(plant(9, true).natural().getFirst() < 0.8 * own);
        Line soft = plant(4, true);
        Part flange = soft.parts.get(3);
        flange.stiffness = 1 / (1 / Shafting.IRON_SHAFT_STIFFNESS + 1 / Shafting.Bush.RUBBER.stiffness);
        flange.loss = Shafting.BUSH_LOSS;
        double softened = soft.natural().getFirst();
        System.out.printf("own %.0f, with rubber %.0f; at 150 r/min %.2f against %.2f%n", own, softened, soft.at(150), plant(4, true).at(150));
        assertTrue(softened < 0.7 * own && soft.at(softened / 2) < there / 3, "Rubber: " + softened + ", " + soft.at(softened / 2));
        assertTrue(soft.at(150) < plant(4, true).at(150), "and at line speed it is well past it");
        // So does a belt.
        Line belted = new Line();
        belted.add(engine());
        belted.add(flywheel());
        Part pulley = new Part(), far = new Part();
        pulley.span = far.span = 4;
        belted.add(pulley);
        belted.add(far, Link.BELT);
        belted.add(dynamo());
        assertTrue(belted.natural().getFirst() < 0.7 * own, "A belt is softer than any shaft: " + belted.natural());
        // The wheel beside the engine holds it steady; at the far end the engine twists the whole line against it.
        double beside = plant(4, true).at(150), faraway = plant(4, false).at(150);
        System.out.printf("flywheel beside the engine %.2f mm/s, at the far end %.2f%n", beside, faraway);
    }

    @Test
    void whatIsPassedQuicklyHasNoTimeToSwing() {
        double critical = plant(4, true).natural().getFirst() / 2, slowly = 0, quickly = 0;
        for (boolean hurried : new boolean[] {true, false}) {
            Line line = plant(4, true);
            double worst = 0;
            for (double rpm = critical * 0.6; rpm < critical * 1.4; rpm += hurried ? critical * 0.1 : critical * 0.004) {
                for (Part part : line.parts) {
                    part.held = Shafting.rpm(rpm);
                    part.speed = part.held;
                    part.aim = part.held * 1.05;
                }
                line.settle(1);
                worst = Math.max(worst, line.worst());
            }
            if (hurried) quickly = worst; else slowly = worst;
        }
        System.out.printf("through the critical speed in 8 s: %.1f mm/s; in 200 s: %.1f%n", quickly, slowly);
        assertTrue(quickly < slowly / 2, quickly + " against " + slowly);
    }

    private static final double HOUR = 3600;

    /** 一直开着，几个钟头漏到九成以下。 */
    private static double hours(Packing.Duty duty, Packing packing, double form, double dryness) {
        double worn = 0;
        for (int second = 0; second < 400 * HOUR; second++) {
            worn = Math.min(1, worn + packing.worn(1, dryness, duty.kelvin()));
            if (duty.kept(form, packing, worn) < 0.9) return second / HOUR;
        }
        return Double.POSITIVE_INFINITY;
    }

    @Test
    void ringsAndPackingWearOutInTheOrderTheyDid() {
        Packing.Duty watt = SteamRules.Engine.WATT.piston(), high = SteamRules.Engine.HIGH_PRESSURE.piston(), newcomen = SteamRules.Engine.ATMOSPHERIC.piston();
        double hemp = hours(watt, Packing.HEMP, 300, 0), rings = hours(high, Packing.RINGS, 30, 0), dry = hours(high, Packing.RINGS, 30, 1), burnt = hours(high, Packing.HEMP, 30, 0);
        System.out.printf("hemp in Watt's engine %.1f h, iron rings at five atmospheres %.1f h, dry %.2f h, hemp there %.2f h, leather under water %.1f h%n", hemp, rings, dry, burnt, hours(newcomen, Packing.LEATHER, 2000, 0));
        assertTrue(hemp > 3 && rings > 2 * hemp && dry < rings / 20 && burnt < hemp / 20, "hemp " + hemp + ", rings " + rings + ", dry " + dry + ", scorched " + burnt);
        assertTrue(!high.suits(Packing.HEMP) && !high.suits(Packing.LEATHER) && watt.suits(Packing.HEMP) && !watt.suits(Packing.LEATHER) && newcomen.suits(Packing.LEATHER));
        assertTrue(watt.kept(1200, Packing.HEMP, 0) > 0.99 && watt.kept(1200, Packing.RINGS, 0) < 0.6, "Iron rings do not follow a cylinder that hemp follows");
        for (SteamRules.Engine engine : SteamRules.Engine.values()) {
            if (engine.piston() != null) assertTrue(engine.piston().kept(0, engine.piston().built(), 1) < 0.9, engine + " leaks in the end: " + engine.piston().kept(0, engine.piston().built(), 1));
        }
        assertTrue(com.trtr.process.EngineRules.compression(0, 0.2) > 0.98 && com.trtr.process.EngineRules.compression(0, 0.5) < 0.9 && com.trtr.process.EngineRules.compression(0, 1) < 0.6);

        // Cogs: years at a light load, and a hundred times sooner dry; hammering goes with the square.
        double cogs = 0.3 / Shafting.teethWorn(1500, 0, Shafting.MILL, 0) / HOUR, heavy = 0.3 / Shafting.teethWorn(6000, 0, Shafting.LINE, 0) / HOUR;
        System.out.printf("cogs a third thinner: %.0f h at the mill, %.0f h hard driven at line speed; belts half worn: %.0f h creeping at 10 kW%n", cogs, heavy, 0.4 / Shafting.beltWorn(200, 4) / HOUR);
        assertTrue(cogs > 100 && heavy > 5 && heavy < cogs && Shafting.teethWorn(1000, 3000, 1, 0) > 20 * Shafting.teethWorn(1000, 0, 1, 0));
        assertTrue(Shafting.teethHold(0.3) < 0.5 * Shafting.GEARBOX_TORQUE);
    }
}
