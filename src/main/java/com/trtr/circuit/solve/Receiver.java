package com.trtr.circuit.solve;

import java.util.function.DoubleUnaryOperator;

/**
 * 当收音机用的板子：天线和地接在两头，听筒接在输出上，问它收得到什么。只看结果，不管里面怎么接。
 */
public final class Receiver {
    /** 听筒按 1 kHz 算，继电器跟得上的起伏按 5 Hz 算。 */
    public static final double VOICE = 2 * Math.PI * 1000, KEYING = 2 * Math.PI * 5;
    /** 量灵敏度用的信号，V：小到处处还是平方律。 */
    private static final double FAINT = 1e-6;
    public static final double LOWEST = 1e5, HIGHEST = 3e7;

    /** 一条调谐曲线：峰在哪、一伏平方得几安、响应掉一半时有多宽。 */
    public record Tuning(double hertz, double amperesPerSquareVolt, double width) {}

    private final Solver solver;
    private final Aerial aerial;
    private final Aerial.Port port;
    private final int output;
    private final Solver.Growth howl;
    private final double audio;
    /** 输出件是金属屑检波器：它认高频电压的高低，不用先检波。大于零时是它的电阻，Ω。 */
    private final double coherer;
    private DoubleUnaryOperator sensitivity;

    public Receiver(Network net, Aerial aerial, Aerial.Port port, int output, double audio) {
        this(net, aerial, port, output, audio, 0);
    }

    /** net 上天线、听筒、电源都已接好。audio 是输出件跟得上的角频率。 */
    public Receiver(Network net, Aerial aerial, Aerial.Port port, int output, double audio, double coherer) {
        this.coherer = coherer;
        this.solver = new Solver(net);
        this.aerial = aerial;
        this.port = port;
        this.output = output;
        this.audio = audio;
        solver.operate();
        this.howl = solver.growing(300, 1e8);
    }

    public Solver solver() {
        return solver;
    }

    /** 直流工作点算得出来。 */
    public boolean works() {
        return solver.settled();
    }

    /** 自己振起来了：反馈太紧，听筒里只有啸叫。没有返回 null。 */
    public Solver.Growth howl() {
        return howl;
    }

    private void tune(double hertz, double emf) {
        solver.network().setSourceOhms(port.source(), aerial.ohms(hertz));
        solver.network().setSignal(port.source(), emf);
    }

    private double volts(double hertz) {
        return coherer * solver.coilAmplitude(solver.respond(2 * Math.PI * hertz), output);
    }

    /** 一个频率上弱信号的灵敏度，A/V²；金属屑检波器是电压放大倍数的平方。 */
    public double sensitivity(double hertz) {
        if (!works()) return 0;
        if (coherer > 0) {
            tune(hertz, 1);
            double gain = volts(hertz);
            return gain * gain;
        }
        if (sensitivity == null) sensitivity = solver.sensitivity(audio, output);
        tune(hertz, FAINT);
        return sensitivity.applyAsDouble(2 * Math.PI * hertz) / (FAINT * FAINT);
    }

    /** 来波在天线里感应出 emf 伏（峰值）时，听筒里跟着起伏的电流，A；金属屑检波器两端是多少伏。 */
    public double current(double hertz, double emf) {
        if (!works() || howl != null || emf <= 0) return 0;
        tune(hertz, emf);
        if (coherer > 0) return volts(hertz);
        return solver.detected(2 * Math.PI * hertz, audio, output);
    }

    /** 扫一遍，找最灵敏的频率。 */
    public Tuning tuning() {
        if (!works()) return new Tuning(0, 0, 0);
        double best = 0, at = 0, ratio = Math.pow(10, 1 / 220.0);
        for (double f = LOWEST; f < HIGHEST; f *= ratio) {
            double here = sensitivity(f);
            if (here > best) {
                best = here;
                at = f;
            }
        }
        if (best <= 0) return new Tuning(0, 0, 0);
        double low = at / ratio, high = at * ratio;
        for (int k = 0; k < 30; k++) {
            double p = low + 0.382 * (high - low), q = low + 0.618 * (high - low);
            if (sensitivity(p) < sensitivity(q)) low = p;
            else high = q;
        }
        at = 0.5 * (low + high);
        best = sensitivity(at);
        return new Tuning(at, best, edge(at, best, 1) - edge(at, best, -1));
    }

    /** 从峰往一边走，响应掉一半的地方。 */
    private double edge(double peak, double best, int side) {
        double step = peak * 2e-4, near = peak;
        for (int k = 0; k < 60; k++) {
            double next = near + side * step;
            if (next < LOWEST / 2 || next > 2 * HIGHEST) return next;
            if (sensitivity(next) < best / 2) {
                double far = next;
                for (int j = 0; j < 20; j++) {
                    double middle = 0.5 * (near + far);
                    if (sensitivity(middle) < best / 2) far = middle;
                    else near = middle;
                }
                return near;
            }
            near = next;
            step *= 1.25;
        }
        return near;
    }
}
