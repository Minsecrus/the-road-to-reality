package com.trtr.circuit;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Network;
import com.trtr.circuit.solve.Receiver;
import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Spark;
import com.trtr.circuit.solve.Transient;

/**
 * 示波器屏上的两条线。横向 {@link #COLUMNS} 格，每格记这一小段时间里的最低和最高，所以高频快到分不开时看见的是它的包络。
 *
 * @param low   两个通道每格的最低电压
 * @param high  最高电压
 * @param span  整屏多长时间，s
 */
public record Trace(double[][] low, double[][] high, double span) {
    public static final int COLUMNS = 200;
    private static final int MOST_STEPS = 60000;
    /** 试收音机用的信号：5 mV，1 kHz 的音调了八成。 */
    private static final double TEST_EMF = 5e-3, TONE = 1000, DEPTH = 0.8;

    /** 时间档：0 看清一个个周期，1 看它怎么变。 */
    public static Trace run(Board board, CircuitBlock.Kind kind, double volts, Aerial aerial, Hookup.Load load, int[] inputs, int[] probes, int base) {
        Hookup hookup = switch (kind) {
            case CRYSTAL_RECEIVER, RADIO_RECEIVER -> Hookup.receiver(board, volts, aerial, load);
            case RADIO_TRANSMITTER -> Hookup.transmitter(board, volts, aerial);
            case SPARK_TRANSMITTER -> Hookup.spark(board, aerial);
            default -> Hookup.control(board, volts, new double[] {inputs[0] * volts / 15, inputs[1] * volts / 15, inputs[2] * volts / 15});
        };
        Network net = hookup.net;
        int[] nodes = {Math.max(0, hookup.wiring.known(probes[0])), Math.max(0, hookup.wiring.known(probes[1]))};
        if (net.tooBig()) return null;
        double[] start = null;
        double step, span, warm = 0, theta = 0.502;
        switch (kind) {
            case CRYSTAL_RECEIVER, RADIO_RECEIVER -> {
                Receiver set = hookup.listen(false);
                if (!set.works()) return null;
                double hertz = set.howl() != null ? Math.max(1000, set.howl().hertz()) : set.tuning().hertz();
                if (hertz <= 0) return null;
                net.setSourceOhms(hookup.port.source(), aerial.ohms(hertz));
                net.setWave(hookup.port.source(), t -> TEST_EMF * (1 + DEPTH * Math.sin(2 * Math.PI * TONE * t)) * Math.sin(2 * Math.PI * hertz * t));
                start = set.solver().state();
                step = 1 / (hertz * (base == 0 ? 32 : 16));
                span = base == 0 ? 6 / hertz : Math.min(2.5 / TONE, 0.8 * MOST_STEPS * step);
                warm = base == 0 ? 150 / hertz : 0.2 * span;
            }
            case RADIO_TRANSMITTER -> {
                Solver solver = new Solver(net);
                if (!solver.operate()) return null;
                Solver.Growth growth = solver.growing(5e4, 5e7);
                double hertz = growth == null ? 1e6 : growth.hertz();
                net.setSourceOhms(hookup.port.source(), aerial.ohms(hertz));
                start = solver.state();
                step = 1 / (hertz * 32);
                span = (base == 0 ? 6 : 200) / hertz;
                warm = base == 0 ? 300 / hertz : 0;
            }
            case SPARK_TRANSMITTER -> {
                net.setVolts(hookup.supply, Spark.GAP_VOLTS);
                Solver solver = new Solver(net);
                if (!solver.operate()) return null;
                start = solver.state();
                double hertz = Math.max(1e5, Hookup.spark(board, aerial).strike(100).hertz());
                net.setVolts(hookup.supply, 0);
                net.setSourceOhms(hookup.supply, 1e9);
                net.setResistance(hookup.contact, 2);
                step = 1 / (hertz * 40);
                span = (base == 0 ? 8 : 80) / hertz;
            }
            default -> {
                step = base == 0 ? 0.0125 : 0.05;
                span = base == 0 ? 2.5 : 60;
                theta = 1;
            }
        }
        Transient run = new Transient(net, start, step, theta);
        if (kind == CircuitBlock.Kind.RADIO_TRANSMITTER) run.nudge(0, 0.1 * Math.max(1, volts));
        for (int k = 0; k < Math.min(MOST_STEPS, (int) (warm / step)); k++) if (!run.step()) return null;
        double[][] low = new double[2][COLUMNS], high = new double[2][COLUMNS];
        for (int channel = 0; channel < 2; channel++) {
            java.util.Arrays.fill(low[channel], Double.POSITIVE_INFINITY);
            java.util.Arrays.fill(high[channel], Double.NEGATIVE_INFINITY);
        }
        int steps = Math.clamp((int) Math.round(span / step), COLUMNS, MOST_STEPS);
        double[] last = {run.volts(nodes[0]), run.volts(nodes[1])};
        for (int k = 0; k < steps; k++) {
            if (!run.step()) return null;
            int column = (int) ((long) k * COLUMNS / steps);
            for (int channel = 0; channel < 2; channel++) {
                double now = run.volts(nodes[channel]);
                // The beam joins one point to the next, so a column holds the end of the one before.
                low[channel][column] = Math.min(low[channel][column], Math.min(now, last[channel]));
                high[channel][column] = Math.max(high[channel][column], Math.max(now, last[channel]));
                last[channel] = now;
            }
        }
        return new Trace(low, high, steps * step);
    }

    /** 接着的电线：直流是一条平线，交流是两个周期多的正弦。 */
    public static Trace line(double volts, double hertz) {
        double span = hertz > 0 ? 2.5 / hertz : 0.05;
        double[][] low = new double[2][COLUMNS], high = new double[2][COLUMNS];
        for (int column = 0; column < COLUMNS; column++) {
            double a = 2 * Math.PI * hertz * span * column / COLUMNS, b = 2 * Math.PI * hertz * span * (column + 1) / COLUMNS;
            double from = hertz > 0 ? Math.sqrt(2) * volts * Math.sin(a) : volts, to = hertz > 0 ? Math.sqrt(2) * volts * Math.sin(b) : volts;
            low[0][column] = Math.min(from, to);
            high[0][column] = Math.max(from, to);
        }
        return new Trace(low, high, span);
    }

    /** 一格（纵向八格）多少伏，才放得下这个通道。 */
    public double perDivision(int channel) {
        double most = 0;
        for (int column = 0; column < COLUMNS; column++) most = Math.max(most, Math.max(Math.abs(low[channel][column]), Math.abs(high[channel][column])));
        if (!(most > 1e-9)) return 1;
        double decade = Math.pow(10, Math.floor(Math.log10(most / 4)));
        for (double step : new double[] {1, 2, 5, 10}) if (most / 4 <= step * decade) return step * decade;
        return 10 * decade;
    }
}
