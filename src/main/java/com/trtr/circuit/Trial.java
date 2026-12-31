package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Airwave;
import com.trtr.circuit.solve.Receiver;
import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Spark;
import com.trtr.circuit.solve.Transient;
import com.trtr.circuit.solve.Transmitter;
import net.minecraft.network.chat.Component;

/**
 * 在电工台上试一块板子：假装插进一台机器，天线是中等的一副，算出各点电压、各处电流和干得成什么。
 * 纯计算，在客户端的后台线程上做，不惊动服务器。
 *
 * @param volts    每个点的电压；没接东西的点是 NaN
 * @param amperes  每个元件里的电流
 * @param pulled   继电器吸着没有
 * @param over     先坏的元件；没有是 -1
 * @param curve    右边那张小图，0～1；没有是空的
 * @param from     小图横轴两头写什么
 */
public record Trial(double[] volts, double[] amperes, boolean[] pulled, int over, List<Component> lines, float[] curve, String from, String to) {
    /** 当哪种机器试。 */
    public enum Use {
        RECEIVER, TRANSMITTER, SPARK, CONTROL;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 台上试验时的天线：12 m 高，一共 30 m 线。 */
    public static final Aerial BENCH_AERIAL = new Aerial(12, 30);
    /** 拿来试收音机的台：5 W，500 格外，中午。 */
    private static final double TRIAL_WATTS = 5, TRIAL_BLOCKS = 500;
    private static final int POINTS = 96;
    private static final int SECONDS = 10;

    public static Trial run(Board board, Use use, int[] levels) {
        List<Component> lines = new ArrayList<>();
        Hookup hookup = switch (use) {
            case RECEIVER -> Hookup.receiver(board, board.volts(), BENCH_AERIAL, Hookup.PHONES);
            case TRANSMITTER -> Hookup.transmitter(board, board.volts(), BENCH_AERIAL);
            case SPARK -> Hookup.spark(board, BENCH_AERIAL);
            case CONTROL -> control(board, levels);
        };
        if (hookup.net.tooBig()) {
            lines.add(message("too_big"));
            return bare(board, lines);
        }
        Solver solver = new Solver(hookup.net);
        if (!solver.operate()) {
            lines.add(message("no_answer"));
            return bare(board, lines);
        }
        double[] volts = new double[board.points()], amperes = new double[board.parts().size()];
        boolean[] pulled = new boolean[amperes.length];
        for (int point = 0; point < volts.length; point++) {
            int node = hookup.wiring.known(point);
            volts[point] = node < 0 ? Double.NaN : solver.volts(node);
        }
        for (int part = 0; part < amperes.length; part++) {
            amperes[part] = hookup.wiring.current(solver, part);
            pulled[part] = hookup.wiring.pulled(part);
        }
        Hookup.Overload over = use == Use.SPARK ? null : hookup.overload(solver, use == Use.TRANSMITTER ? 2 : 1);
        float[] curve = {};
        String from = "", to = "";
        switch (use) {
            case RECEIVER -> {
                Receiver set = hookup.listen(false);
                if (set.howl() != null) {
                    lines.add(message("howl", Parts.si(set.howl().hertz(), "Hz")));
                    break;
                }
                Receiver.Tuning tuning = set.tuning();
                if (tuning.amperesPerSquareVolt() <= 0) {
                    lines.add(message("deaf"));
                    break;
                }
                lines.add(message("tuned", Parts.si(tuning.hertz(), "Hz"), Parts.si(tuning.width(), "Hz")));
                double emf = Math.sqrt(2) * BENCH_AERIAL.height() * Airwave.field(TRIAL_WATTS, TRIAL_BLOCKS, tuning.hertz(), 1);
                double heard = set.current(tuning.hertz(), emf);
                lines.add(message(heard > ReceiverBlockEntity.HEARD_FROM_HORN ? "trial_loud" : heard > 4 * ReceiverBlockEntity.HEARD_IN_PHONES ? "trial_heard"
                        : "trial_faint", Parts.si(heard, "A")));
                curve = new float[POINTS];
                double low = tuning.hertz() / 1.6, high = tuning.hertz() * 1.6;
                for (int k = 0; k < POINTS; k++) {
                    // The scale is logarithmic, three decades high; the best point of each column counts, or a sharp peak would fall between.
                    double best = 0;
                    for (int part = 0; part < 4; part++) best = Math.max(best, set.sensitivity(low * Math.pow(high / low, (k + part / 4.0) / (POINTS - 1))));
                    if (k == POINTS / 2) best = tuning.amperesPerSquareVolt();
                    curve[k] = (float) Math.clamp(1 + Math.log10(best / tuning.amperesPerSquareVolt()) / 3, 0, 1);
                }
                from = Parts.si(low, "Hz");
                to = Parts.si(high, "Hz");
            }
            case TRANSMITTER -> {
                Transmitter.Report report = Hookup.transmitter(board, board.volts(), BENCH_AERIAL).send(false);
                if (!report.swing().alive()) lines.add(message(report.settled() ? "silent" : "no_answer"));
                else {
                    Transmitter.Swing swing = report.swing();
                    lines.add(message("radiates", Parts.si(swing.hertz(), "Hz"), Parts.si(swing.radiatedWatts(), "W"), Parts.si(swing.amperes(), "A")));
                    lines.add(message("draws", Parts.si(swing.inputWatts(), "W")));
                    double heat = swing.inputWatts() - swing.radiatedWatts();
                    if (heat > hookup.plateWatts()) lines.add(message("plates_red", Parts.si(heat, "W"), Parts.si(hookup.plateWatts(), "W")));
                    else if (over != null && !over.volts()) over = null; // it only burns while it does not swing
                    if (!report.stops()) lines.add(message("stuck"));
                    Transmitter.Report voice = Hookup.transmitter(board, board.volts(), BENCH_AERIAL).send(true);
                    lines.add(message(voice.depth() < 0.1 ? "shallow" : "depth", String.format(Locale.ROOT, "%.0f", 100 * voice.depth())));
                }
            }
            case SPARK -> {
                Spark.Report report = hookup.strike(100);
                if (report.radiatedWatts() <= 0) lines.add(message("no_spark"));
                else {
                    lines.add(message("radiates", Parts.si(report.hertz(), "Hz"), Parts.si(report.radiatedWatts(), "W"),
                            Parts.si(Math.sqrt(report.radiatedWatts() / BENCH_AERIAL.radiationOhms(report.hertz())), "A")));
                    lines.add(message("broad", Parts.si(2 * report.halfWidth(), "Hz")));
                    over = Hookup.spark(board, BENCH_AERIAL).punctured(report.volts());
                }
            }
            case CONTROL -> {
                lines.add(message("output", Parts.si(Math.abs(solver.coilCurrent(hookup.output)), "A"),
                        (int) Math.min(15, Math.abs(solver.coilCurrent(hookup.output)) / 1e-3)));
                Hookup fresh = control(board, levels);
                Transient run = new Transient(fresh.net, null, 0.05, 1);
                curve = new float[POINTS];
                for (int step = 0; step < SECONDS * 20 && run.step(); step++) {
                    int column = step * POINTS / (SECONDS * 20);
                    curve[column] = (float) Math.min(1, Math.max(curve[column], Math.abs(run.coilCurrent(fresh.output)) / 0.015));
                }
                from = "0";
                to = SECONDS + " s";
            }
        }
        if (over != null) lines.add(0, BoardMachineBlockEntity.fault(board, over));
        return new Trial(volts, amperes, pulled, over == null ? -1 : over.part(), lines, curve, from, to);
    }

    private static Hookup control(Board board, int[] levels) {
        double volts = board.volts();
        return Hookup.control(board, volts, new double[] {levels[0] * volts / 15, levels[1] * volts / 15, levels[2] * volts / 15});
    }

    private static Component message(String key, Object... values) {
        return Component.translatable("message.trtr.circuit." + key, values);
    }

    private static Trial bare(Board board, List<Component> lines) {
        double[] volts = new double[board.points()];
        java.util.Arrays.fill(volts, Double.NaN);
        return new Trial(volts, new double[board.parts().size()], new boolean[board.parts().size()], -1, lines, new float[0], "", "");
    }
}
