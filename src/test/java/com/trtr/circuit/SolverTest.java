package com.trtr.circuit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Network;
import com.trtr.circuit.solve.Receiver;
import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Transient;
import com.trtr.circuit.solve.Transmitter;
import org.junit.jupiter.api.Test;

/** The circuit solver against circuits worked out by hand: a wrong sign or a lost factor here would go unseen in the game. */
class SolverTest {
    /** The UV-201A of 1922. */
    private static final double PERVEANCE = 6.3e-6, MU = 8;

    private static Solver solved(Network net) {
        Solver solver = new Solver(net);
        assertTrue(solver.operate());
        return solver;
    }

    @Test
    void operatingPoints() {
        // 9 V over 1k and 2k; the other branch a germanium diode and 1k: V = 9 - 1000 I, V = 0.05 ln(1 + I / 2 uA).
        Network net = new Network();
        int plus = net.node(), middle = net.node(), anode = net.node();
        net.source(plus, 0, 9, 1e-3);
        net.resistor(plus, middle, 1000);
        net.resistor(middle, 0, 2000);
        net.resistor(plus, anode, 1000);
        net.junction(anode, 0, 2e-6, 0.05, 0);
        Solver solver = solved(net);
        assertEquals(6, solver.volts(middle), 1e-4);
        double current = (9 - solver.volts(anode)) / 1000;
        assertEquals(0.05 * Math.log(1 + current / 2e-6), solver.volts(anode), 1e-6);

        // The valve of Part's table: 90 V on the plate, -4.5 V on the grid, 2.5 mA.
        net = new Network();
        int plate = net.node(), grid = net.node();
        net.source(plate, 0, 90, 1e-3);
        net.source(grid, 0, -4.5, 1000);
        net.triode(plate, grid, 0, PERVEANCE, MU);
        assertEquals(PERVEANCE * Math.pow(90 - 36, 1.5), solved(net).deviceCurrents(0)[0], 2e-6);

        // Emitter follower: 1 V on the base through 10k, 1k in the emitter, beta 50, Is 1 uA.
        net = new Network();
        int base = net.node(), emitter = net.node();
        plus = net.node();
        net.source(plus, 0, 6, 1e-3);
        net.source(base, 0, 1, 10e3);
        net.transistor(plus, base, emitter, 50, 1e-6);
        net.resistor(emitter, 0, 1000);
        solver = solved(net);
        double[] pins = solver.deviceCurrents(0);
        assertEquals(50, (pins[0] - 1.5e-6) / (pins[1] + 0.5e-6), 0.1); // less what the reversed collector junction leaks: Is (1 + 1/2) and Is / 2
        assertEquals(1 - 1e4 * pins[1] - 0.0257 * Math.log(1 + pins[0] / 1e-6), solver.volts(emitter), 1e-4);
    }

    @Test
    void smallSignals() {
        // 100 uH, 253.3 pF: resonant at 1 MHz; 6.283 ohm makes Q = 100, so the capacitor shows a hundred times the source.
        Network net = new Network();
        int high = net.node(), top = net.node();
        int source = net.source(high, 0, 0, 1e-3);
        net.coil(high, top, 100e-6, 6.283);
        net.capacitor(top, 0, 253.3e-12);
        net.setSignal(source, 1);
        Solver solver = solved(net);
        assertEquals(100, Solver.amplitude(solver.respond(2 * Math.PI * 1e6), top), 0.5);
        assertEquals(1 / (1 - 0.25), Solver.amplitude(solver.respond(Math.PI * 1e6), top), 0.01);

        // A second equal circuit coupled by k = 0.2 splits the peak to f / sqrt(1 +- k); at the first of them both are up.
        int other = net.node();
        int second = net.coil(0, other, 100e-6, 6.283);
        net.capacitor(other, 0, 253.3e-12);
        net.couple(0, second, 0.2);
        solver = solved(net);
        double lower = Solver.amplitude(solver.respond(2 * Math.PI * 1e6 / Math.sqrt(1.2)), other);
        double between = Solver.amplitude(solver.respond(2 * Math.PI * 1e6), other);
        assertTrue(lower > 5 * between, lower + " against " + between);

        // One valve as an amplifier: gain = mu RL / (ra + RL), ra = 1 / (1.5 G sqrt(Va + mu Vg)).
        net = new Network();
        int plus = net.node(), plate = net.node(), grid = net.node();
        net.source(plus, 0, 90, 1e-3);
        net.resistor(plus, plate, 50e3);
        int drive = net.source(grid, 0, -1.5, 1000);
        net.setSignal(drive, 1);
        net.triode(plate, grid, 0, PERVEANCE, MU);
        solver = solved(net);
        double ra = 1 / (1.5 * PERVEANCE * Math.sqrt(solver.volts(plate) - 12));
        assertEquals(MU * 50e3 / (ra + 50e3), Solver.amplitude(solver.respond(2 * Math.PI * 1000), plate), 0.15);
    }

    @Test
    void detection() {
        // A crystal across a source of 100 ohm, phones of 100 ohm: too small to matter beside its 25k.
        // Weak: dI = Is (a / 2V)^2. Strong with a high load: the capacitor charges to nearly the peak.
        Network net = new Network();
        int in = net.node(), out = net.node();
        int source = net.source(in, 0, 0, 1);
        net.junction(in, out, 2e-6, 0.05, 0);
        int phones = net.coil(out, 0, 1e-6, 1);
        net.setSignal(source, 0.005);
        double omega = 2 * Math.PI * 1e6, slow = 2 * Math.PI * 1;
        assertEquals(2e-6 * Math.pow(0.005 / 0.1, 2), solved(net).detected(omega, slow, phones), 3e-11);

        net = new Network();
        in = net.node();
        out = net.node();
        source = net.source(in, 0, 0, 1);
        net.junction(in, out, 2e-6, 0.05, 0);
        net.capacitor(out, 0, 1e-7);
        phones = net.coil(out, 0, 1e-6, 1e6);
        net.setSignal(source, 2);
        // ln I0(x) for x = 40: the load of a megohm sees the peak less 0.05 (0.5 ln(2 pi 40) + ...) volts.
        assertEquals(2 - 0.05 * 0.5 * Math.log(2 * Math.PI * 40), 1e6 * solved(net).detected(omega, slow, phones), 0.1);
    }

    @Test
    void waves() {
        Network net = new Network();
        int plus = net.node(), top = net.node();
        net.source(plus, 0, 10, 1);
        net.resistor(plus, top, 1e5 - 1);
        net.capacitor(top, 0, 1e-5);
        Transient slow = new Transient(net, null, 0.01, 1);
        for (int k = 0; k < 100; k++) slow.step();
        assertEquals(10 * (1 - Math.exp(-1)), slow.volts(top), 0.03, "one time constant of 1 s");

        // A relay with its own break contact in its circuit buzzes; pulling at 5 mA, it lets go below half of that.
        net = new Network();
        plus = net.node();
        int coil = net.node(), make = net.node();
        int supply = net.source(plus, 0, 10, 1);
        int relay = net.relay(coil, 0, plus, make, coil, 5e-3, 1000, 0.1);
        Transient buzzer = new Transient(net, null, 0.05, 1);
        int throwsOf = 0;
        for (int k = 0; k < 20; k++) {
            boolean before = net.pulled(relay);
            buzzer.step();
            if (net.pulled(relay) != before) throwsOf++;
        }
        assertTrue(throwsOf > 10, "threw " + throwsOf + " times");
        assertEquals(10, net.sourceCurrent(solved(net).state(), supply) * 1000, 1.1, "10 V over 1k");
    }

    /** One coil between plate and grid, the aerial for the plate's condenser, the grid's one to earth (Colpitts, 1918). */
    private static Network oscillator(Aerial aerial, double feedback, Aerial.Port[] port) {
        Network net = new Network();
        int plus = net.node(), plate = net.node(), grid = net.node(), cathode = net.node(), top = net.node(), bottom = net.node();
        net.source(plus, 0, 110, 20);
        net.resistor(cathode, 0, 1);
        net.coil(plus, plate, 2e-3, 20);
        net.capacitor(plate, top, 2e-9);
        net.triode(plate, grid, cathode, PERVEANCE, MU);
        net.coil(top, bottom, 200e-6, 2);
        net.capacitor(bottom, 0, feedback);
        net.capacitor(bottom, grid, 250e-12);
        net.resistor(grid, 0, 10e3);
        port[0] = aerial.attach(net, top);
        return net;
    }

    @Test
    void oscillation() {
        Aerial aerial = new Aerial(12, 30);
        Aerial.Port[] port = new Aerial.Port[1];
        Transmitter.Report report = Transmitter.analyse(oscillator(aerial, 400e-12, port), aerial, port[0], 0, 0, false);
        double series = 1 / (1 / aerial.farads() + 1 / 400e-12), expected = 1 / (2 * Math.PI * Math.sqrt(200e-6 * series));
        assertEquals(expected, report.swing().hertz(), 0.08 * expected);
        assertTrue(report.stops() && report.swing().radiatedWatts() > 0.01 && report.swing().radiatedWatts() < 0.5 * report.swing().inputWatts(),
                report.toString());
        // The grid gets the part of the swing left over from the big condenser: too little of it and nothing starts.
        assertNull(solved(oscillator(aerial, 10e-9, port)).growing(5e4, 5e7));
        assertNotNull(solved(oscillator(aerial, 400e-12, port)).growing(5e4, 5e7));
    }

    @Test
    void crystalSet() {
        double[] found = new double[2];
        for (int k = 0; k < 2; k++) {
            Aerial aerial = new Aerial(k == 0 ? 12 : 6, k == 0 ? 30 : 15);
            Network net = new Network();
            int top = net.node(), out = net.node();
            Aerial.Port port = aerial.attach(net, top);
            net.coil(top, 0, 200e-6, 5);
            net.capacitor(top, 0, 200e-12);
            net.junction(top, out, 2e-6, 0.045, 200);
            net.capacitor(out, 0, 1e-9);
            Receiver set = new Receiver(net, aerial, port, net.coil(out, 0, 1.5, 2000), Receiver.VOICE);
            Receiver.Tuning tuning = set.tuning();
            double expected = 1 / (2 * Math.PI * Math.sqrt(200e-6 * (200e-12 + aerial.farads())));
            assertEquals(expected, tuning.hertz(), 0.03 * expected);
            assertNull(set.howl());
            // The quick sweep and the full calculation are the same thing for a faint signal.
            assertEquals(tuning.amperesPerSquareVolt() * 1e-8, set.current(tuning.hertz(), 1e-4), 1e-3 * tuning.amperesPerSquareVolt() * 1e-8);
            assertTrue(set.current(1.3 * tuning.hertz(), 1e-3) < 0.05 * set.current(tuning.hertz(), 1e-3), "a station a third higher up is not heard");
            found[k] = set.current(tuning.hertz(), 1);
        }
        assertTrue(found[0] > 1e-6 && found[0] < 1e-3, "microamperes in the phones, not more: " + found[0]);
    }
}
