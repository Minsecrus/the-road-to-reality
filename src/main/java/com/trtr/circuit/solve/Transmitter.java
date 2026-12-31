package com.trtr.circuit.solve;

/**
 * 当发射机用的板子：电源、天线、电键（或话筒）接好，看它振不振、振多大、天线上辐射出去多少。
 * 先用 {@link Solver#growing} 问会不会起振、多高的频率，再逐步算到振幅不变。
 */
public final class Transmitter {
    /** 一个周期分这么多步；至多算这么多周期。 */
    private static final int STEPS = 32, MOST_CYCLES = 480, BLOCK = 8, WINDOW = 1024;
    private static final double[] HANN = new double[WINDOW];

    static {
        for (int k = 0; k < WINDOW; k++) HANN[k] = 0.5 - 0.5 * Math.cos(2 * Math.PI * k / WINDOW);
    }

    /** 炭粒话筒：静着 100 Ω 上下，说话时跟着声压在这两头之间变。 */
    public static final double MICROPHONE_LOW = 50, MICROPHONE_HIGH = 150;
    /** 能往外发的频率，Hz。 */
    public static final double LOWEST = 5e4, HIGHEST = 5e7;

    /** amperes：天线电流的有效值。input：从高压电源取的功率。 */
    public record Swing(double hertz, double amperes, double radiatedWatts, double inputWatts) {
        public static final Swing NONE = new Swing(0, 0, 0, 0);

        public boolean alive() {
            return radiatedWatts > 1e-7;
        }
    }

    /**
     * stops：松开电键就不发了。depth：对着话筒说话时振幅起伏的一半与平均之比，0 是话音加不上去。
     */
    public record Report(boolean settled, Swing swing, boolean stops, double depth) {}

    public static Report analyse(Network net, Aerial aerial, Aerial.Port port, int supply, int contact, boolean microphone) {
        net.setResistance(contact, microphone ? Math.sqrt(MICROPHONE_LOW * MICROPHONE_HIGH) : Network.CLOSED);
        Solver solver = new Solver(net);
        if (!solver.operate()) return new Report(false, Swing.NONE, false, 0);
        Swing on = run(solver, aerial, port, supply);
        if (!on.alive()) return new Report(true, on, true, 0);
        if (!microphone) {
            net.setResistance(contact, Network.OPEN);
            Solver open = new Solver(net);
            boolean stops = open.operate() && open.growing(LOWEST, HIGHEST) == null;
            return new Report(true, on, stops, 0);
        }
        double[] sides = new double[2];
        for (int side = 0; side < 2; side++) {
            net.setResistance(contact, side == 0 ? MICROPHONE_LOW : MICROPHONE_HIGH);
            Solver shifted = new Solver(net);
            sides[side] = shifted.operate() ? run(shifted, aerial, port, supply).amperes() : 0;
        }
        double sum = sides[0] + sides[1];
        return new Report(true, on, true, sum <= 0 ? 0 : Math.abs(sides[0] - sides[1]) / sum);
    }

    private static Swing run(Solver solver, Aerial aerial, Aerial.Port port, int supply) {
        Solver.Growth growth = solver.growing(LOWEST, HIGHEST);
        if (growth == null) return Swing.NONE;
        Swing swing = run(solver, aerial, port, supply, growth.hertz());
        // It may start in one mode and settle in another, higher one: then the steps were too coarse, so once more.
        return swing.hertz > 1.5 * growth.hertz() ? run(solver, aerial, port, supply, swing.hertz) : swing;
    }

    private static Swing run(Solver solver, Aerial aerial, Aerial.Port port, int supply, double start) {
        Network net = solver.network();
        Network.Source battery = net.sources.get(supply);
        net.setSourceOhms(port.source(), aerial.ohms(start));
        double h = 1 / (start * STEPS);
        Transient wave = new Transient(net, solver.state(), h, 0.502);
        wave.nudge(0, 0.1 * Math.max(1, Math.abs(battery.volts)));
        double[] trace = new double[WINDOW];
        double before = 0, power = 0;
        int steady = 0, filled = 0;
        for (int cycle = 0; cycle < MOST_CYCLES && (steady < 4 || filled < WINDOW); cycle += BLOCK) {
            double square = 0, drawn = 0;
            for (int step = 0; step < BLOCK * STEPS; step++, filled++) {
                if (!wave.step()) return Swing.NONE;
                double current = wave.coilCurrent(port.coil());
                trace[filled % WINDOW] = current;
                square += current * current;
                drawn += (battery.volts - (wave.volts(battery.p) - wave.volts(battery.n))) * battery.siemens * battery.volts;
            }
            power = drawn / (BLOCK * STEPS);
            steady = Math.abs(square - before) < 0.02 * square ? steady + 1 : 0;
            before = square;
        }
        // The strongest line in the last cycles of the aerial current; its harmonics are left out.
        double best = 0, at = 0, step = 1.0 / (4 * h * WINDOW);
        for (double f = start / 4; f < 5 * start; f += step) {
            double size = line(trace, filled, f * h);
            if (size > best) {
                best = size;
                at = f;
            }
        }
        double low = at - step, high = at + step;
        for (int k = 0; k < 20; k++) {
            double p = low + 0.382 * (high - low), q = low + 0.618 * (high - low);
            if (line(trace, filled, p * h) < line(trace, filled, q * h)) low = p;
            else high = q;
        }
        double hertz = 0.5 * (low + high), rms = line(trace, filled, hertz * h) / Math.sqrt(2);
        return new Swing(hertz, rms, rms * rms * aerial.radiationOhms(hertz), Math.max(0, power));
    }

    /** 一段波形里某个频率的幅度，加了 Hann 窗。turns：每一步转几分之几圈。 */
    private static double line(double[] trace, int filled, double turns) {
        double re = 0, im = 0, cos = Math.cos(2 * Math.PI * turns), sin = Math.sin(2 * Math.PI * turns), c = 1, s = 0;
        for (int k = 0; k < WINDOW; k++) {
            double value = trace[(filled + k) % WINDOW] * HANN[k];
            re += value * c;
            im += value * s;
            double next = c * cos - s * sin;
            s = s * cos + c * sin;
            c = next;
        }
        return Math.hypot(re, im) * 4 / WINDOW;
    }

    private Transmitter() {}
}
