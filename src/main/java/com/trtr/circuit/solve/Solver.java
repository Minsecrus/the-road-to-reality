package com.trtr.circuit.solve;

import java.util.ArrayList;
import java.util.List;

import com.trtr.circuit.solve.Network.Capacitor;
import com.trtr.circuit.solve.Network.Coil;
import com.trtr.circuit.solve.Network.Conductance;
import com.trtr.circuit.solve.Network.Placed;
import com.trtr.circuit.solve.Network.Source;

/**
 * 解一张电路的三种问法，都以直流工作点为起点：
 *
 * <ul>
 * <li>{@link #operate}：电源接上、一切平静以后，各点多少伏、各处多少安。非线性元件用牛顿法，一次不成就把电源从零慢慢升上去。
 * <li>{@link #respond}：在工作点上加一个很小的交流信号，各点跟着动多少。复数算，频率随便给。
 * <li>{@link #growing}：不加信号会不会自己越振越大。找导纳矩阵行列式在右半平面的零点（Nyquist 1932 的老办法）。
 * <li>{@link #detected}：高频信号经过弯曲的特性，平均电流变了多少——检波。信号大小不限。
 * </ul>
 *
 * 不可多线程共用一个；{@link Network} 里的电源、可变电阻改了以后重新 {@link #operate}。
 */
public final class Solver {
    private static final int MAX_ITERATIONS = 80;
    /** 一个周期里取几点求平均。 */
    private static final int PHASES = 24;
    private static final double[] COS = new double[PHASES], SIN = new double[PHASES];

    static {
        for (int k = 0; k < PHASES; k++) {
            COS[k] = Math.cos(2 * Math.PI * (k + 0.5) / PHASES);
            SIN[k] = Math.sin(2 * Math.PI * (k + 0.5) / PHASES);
        }
    }

    /** 叠在工作点上的高频，和音频下电容、线圈各算多大。 */
    private record Carrier(double[] re, double[] im, double audio, double[] rest) {}

    private final Network net;
    private final int size;
    private double[] x;
    private boolean settled;
    private List<double[][]> slopes = List.of();

    public Solver(Network net) {
        this.net = net;
        this.size = net.unknowns();
    }

    public Network network() {
        return net;
    }

    /** 工作点求出来了没有。 */
    public boolean settled() {
        return settled;
    }

    /** 工作点上这个节点的电压。 */
    public double volts(int node) {
        return Network.volts(x, node);
    }

    /** 工作点上这只线圈里的电流。 */
    public double coilCurrent(int coil) {
        return x[net.currentOf(coil)];
    }

    public double sourceCurrent(int source) {
        return net.sourceCurrent(x, source);
    }

    /** 工作点的全部未知数。 */
    public double[] state() {
        return x.clone();
    }

    /** 工作点上流进第 device 个非线性元件各脚的电流。 */
    public double[] deviceCurrents(int device) {
        Placed it = net.devices.get(device);
        double[] v = new double[it.pins().length], i = new double[v.length];
        for (int k = 0; k < v.length; k++) v[k] = volts(it.pins()[k]);
        it.device().eval(v, i, new double[v.length][v.length]);
        return i;
    }

    /** 求工作点。继电器按算出的线圈电流拨，拨了再算，来回几次就停。 */
    public boolean operate() {
        x = new double[size];
        settled = !net.tooBig() && direct();
        for (int round = 0; settled && round < 6 && net.switchRelays(x); round++) settled = newton(x, 1, null);
        slopes = slopesAt(null);
        return settled;
    }

    private boolean direct() {
        if (newton(x, 1, null)) return true;
        java.util.Arrays.fill(x, 0);
        // The supply brought up in steps: each answer starts the next.
        for (int step = 1; step <= 20; step++) {
            if (!newton(x, step / 20.0, null)) return false;
        }
        return true;
    }

    // ---- Newton on the direct-current network (with a carrier: on its average over a cycle)

    private static void average(Placed it, double[] v, double[] i, double[][] g, Carrier carrier) {
        if (carrier == null) {
            it.device().eval(v, i, g);
            return;
        }
        int pins = v.length;
        double[] at = new double[pins], current = new double[pins];
        double[][] slope = new double[pins][pins];
        java.util.Arrays.fill(i, 0);
        for (double[] row : g) java.util.Arrays.fill(row, 0);
        for (int phase = 0; phase < PHASES; phase++) {
            for (int k = 0; k < pins; k++) {
                int node = it.pins()[k];
                at[k] = v[k] + (node == 0 ? 0 : carrier.re[node - 1] * COS[phase] - carrier.im[node - 1] * SIN[phase]);
            }
            it.device().eval(at, current, slope);
            for (int j = 0; j < pins; j++) {
                i[j] += current[j] / PHASES;
                for (int k = 0; k < pins; k++) g[j][k] += slope[j][k] / PHASES;
            }
        }
    }

    private boolean newton(double[] x, double scale, Carrier carrier) {
        double[][] a = new double[size][size];
        double[] b = new double[size];
        double[][] old = new double[net.devices.size()][];
        for (int d = 0; d < old.length; d++) {
            int[] pins = net.devices.get(d).pins();
            old[d] = new double[pins.length];
            for (int k = 0; k < pins.length; k++) old[d][k] = Network.volts(x, pins[k]);
        }
        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            Network.clear(a, b);
            net.stampFixed(a, b, scale, Double.NaN);
            double omega = carrier == null ? 0 : carrier.audio;
            for (int index = 0; index < net.coils.size(); index++) {
                Coil coil = net.coils.get(index);
                int row = net.currentOf(index);
                double reactance = omega * coil.henries();
                a[row][row] -= coil.ohms() + reactance;
                if (carrier != null) b[row] -= reactance * carrier.rest[row];
            }
            if (carrier != null) {
                for (Capacitor it : net.capacitors) {
                    double siemens = omega * it.farads();
                    Network.conduct(a, it.p(), it.n(), siemens);
                    Network.inject(b, it.p(), it.n(), siemens * (Network.volts(carrier.rest, it.p()) - Network.volts(carrier.rest, it.n())));
                }
            }
            boolean limited = stampDevices(net, a, b, x, old, iteration > 0, carrier);
            if (!Network.solve(a, b)) return false;
            double worst = 0;
            for (int k = 0; k < size; k++) {
                if (Double.isNaN(b[k])) return false;
                double floor = k < net.nodes() - 1 ? 1e-7 : 1e-11;
                worst = Math.max(worst, Math.abs(b[k] - x[k]) / (floor + 1e-8 * Math.abs(b[k])));
                x[k] = b[k];
            }
            if (worst < 1 && !limited) return true;
        }
        return false;
    }

    /** 把非线性元件在各自此刻的电压上换成斜率加电流源。old 记住每个元件上一次的电压。 */
    static boolean stampDevices(Network net, double[][] a, double[] b, double[] x, double[][] old, boolean limit) {
        return stampDevices(net, a, b, x, old, limit, null);
    }

    private static boolean stampDevices(Network net, double[][] a, double[] b, double[] x, double[][] old, boolean limit, Carrier carrier) {
        boolean limited = false;
        for (int d = 0; d < net.devices.size(); d++) {
            Placed it = net.devices.get(d);
            int[] pins = it.pins();
            double[] v = new double[pins.length], i = new double[pins.length];
            double[][] g = new double[pins.length][pins.length];
            for (int k = 0; k < pins.length; k++) v[k] = Network.volts(x, pins[k]);
            if (limit) limited |= it.device().limit(v, old[d]);
            old[d] = v.clone();
            average(it, v, i, g, carrier);
            for (int j = 0; j < pins.length; j++) {
                if (pins[j] == 0) continue;
                int row = pins[j] - 1;
                double constant = i[j];
                for (int k = 0; k < pins.length; k++) {
                    constant -= g[j][k] * v[k];
                    if (pins[k] > 0) a[row][pins[k] - 1] += g[j][k];
                }
                b[row] -= constant;
            }
        }
        return limited;
    }

    private List<double[][]> slopesAt(Carrier carrier) {
        return slopesAt(x, carrier);
    }

    private List<double[][]> slopesAt(double[] at, Carrier carrier) {
        List<double[][]> all = new ArrayList<>();
        for (Placed it : net.devices) {
            int pins = it.pins().length;
            double[] v = new double[pins];
            for (int k = 0; k < pins; k++) v[k] = Network.volts(at, it.pins()[k]);
            double[][] g = new double[pins][pins];
            average(it, v, new double[pins], g, carrier);
            all.add(g);
        }
        return all;
    }

    // ---- small signals

    /** 复频率 s = sigma + j omega 上的导纳矩阵。transposed 时转置（求"每一处对输出有多大影响"用）。 */
    private void stampComplex(double[][] ar, double[][] ai, double sigma, double omega, List<double[][]> slopes) {
        for (int k = 0; k < size; k++) {
            java.util.Arrays.fill(ar[k], 0);
            java.util.Arrays.fill(ai[k], 0);
        }
        net.stampFixed(ar, new double[size], 0, Double.NaN);
        for (Capacitor it : net.capacitors) {
            Network.conduct(ar, it.p(), it.n(), sigma * it.farads());
            Network.conduct(ai, it.p(), it.n(), omega * it.farads());
        }
        double[][] henries = net.inductance();
        for (int i = 0; i < henries.length; i++) {
            int row = net.currentOf(i);
            ar[row][row] -= net.coils.get(i).ohms();
            for (int k = 0; k < henries.length; k++) {
                ar[row][net.currentOf(k)] -= sigma * henries[i][k];
                ai[row][net.currentOf(k)] -= omega * henries[i][k];
            }
        }
        for (int d = 0; d < net.devices.size(); d++) {
            int[] pins = net.devices.get(d).pins();
            double[][] g = slopes.get(d);
            for (int j = 0; j < pins.length; j++) {
                for (int k = 0; k < pins.length; k++) {
                    if (pins[j] > 0 && pins[k] > 0) ar[pins[j] - 1][pins[k] - 1] += g[j][k];
                }
            }
        }
    }

    /**
     * 复数消去。br、bi 可为空（只要行列式）。返回 {ln|行列式|, 相角}；相角是各主元相角之和，未折回一圈之内。
     */
    private static double[] eliminate(double[][] ar, double[][] ai, double[] br, double[] bi) {
        int n = ar.length;
        double log = 0, angle = 0;
        for (int c = 0; c < n; c++) {
            int pivot = c;
            double best = -1;
            for (int row = c; row < n; row++) {
                double sizeOf = ar[row][c] * ar[row][c] + ai[row][c] * ai[row][c];
                if (sizeOf > best) {
                    best = sizeOf;
                    pivot = row;
                }
            }
            if (!(best > 1e-60)) return new double[] {Double.NEGATIVE_INFINITY, 0};
            if (pivot != c) {
                double[] t = ar[pivot];
                ar[pivot] = ar[c];
                ar[c] = t;
                t = ai[pivot];
                ai[pivot] = ai[c];
                ai[c] = t;
                if (br != null) {
                    double r = br[pivot];
                    br[pivot] = br[c];
                    br[c] = r;
                    r = bi[pivot];
                    bi[pivot] = bi[c];
                    bi[c] = r;
                }
                angle += Math.PI;
            }
            double pr = ar[c][c], pi = ai[c][c];
            log += 0.5 * Math.log(best);
            angle += Math.atan2(pi, pr);
            double[] topR = ar[c], topI = ai[c];
            for (int row = c + 1; row < n; row++) {
                double lr = ar[row][c], li = ai[row][c];
                if (lr == 0 && li == 0) continue;
                double fr = (lr * pr + li * pi) / best, fi = (li * pr - lr * pi) / best;
                double[] lineR = ar[row], lineI = ai[row];
                for (int k = c + 1; k < n; k++) {
                    lineR[k] -= fr * topR[k] - fi * topI[k];
                    lineI[k] -= fr * topI[k] + fi * topR[k];
                }
                if (br != null) {
                    br[row] -= fr * br[c] - fi * bi[c];
                    bi[row] -= fr * bi[c] + fi * br[c];
                }
            }
        }
        if (br != null) {
            for (int row = n - 1; row >= 0; row--) {
                double sr = br[row], si = bi[row];
                for (int k = row + 1; k < n; k++) {
                    sr -= ar[row][k] * br[k] - ai[row][k] * bi[k];
                    si -= ar[row][k] * bi[k] + ai[row][k] * br[k];
                }
                double pr = ar[row][row], pi = ai[row][row], square = pr * pr + pi * pi;
                br[row] = (sr * pr + si * pi) / square;
                bi[row] = (si * pr - sr * pi) / square;
            }
        }
        return new double[] {log, angle};
    }

    /** 各电源的 {@link Network#setSignal 信号} 一起加上，角频率 omega，各未知数的复幅度 {实部, 虚部}。 */
    public double[][] respond(double omega) {
        return respond(omega, slopes);
    }

    private double[][] respond(double omega, List<double[][]> slopes) {
        double[] br = new double[size], bi = new double[size];
        for (Source it : net.sources) Network.inject(br, it.p, it.n, it.signal * it.siemens);
        return respond(omega, slopes, br, bi);
    }

    private double[][] respond(double omega, List<double[][]> slopes, double[] br, double[] bi) {
        double[][] ar = new double[size][size], ai = new double[size][size];
        stampComplex(ar, ai, 0, omega, slopes);
        eliminate(ar, ai, br, bi);
        return new double[][] {br, bi};
    }

    /** respond 的结果里一个节点的幅度。 */
    public static double amplitude(double[][] response, int node) {
        return node == 0 ? 0 : Math.hypot(response[0][node - 1], response[1][node - 1]);
    }

    public double coilAmplitude(double[][] response, int coil) {
        int k = net.currentOf(coil);
        return Math.hypot(response[0][k], response[1][k]);
    }

    // ---- self-oscillation

    /** 一个越振越大的模式：每秒长大 e^sigma 倍，角频率 omega。 */
    public record Growth(double sigma, double omega) {
        public double hertz() {
            return omega / (2 * Math.PI);
        }
    }

    private double[] determinant(double sigma, double omega) {
        double[][] ar = new double[size][size], ai = new double[size][size];
        stampComplex(ar, ai, sigma, omega, slopes);
        return eliminate(ar, ai, null, null);
    }

    private static double wrap(double angle) {
        return angle - 2 * Math.PI * Math.rint(angle / (2 * Math.PI));
    }

    /** 相角随频率走的一段：太陡就对半再分，直到看得清是往上还是往下。 */
    private void walk(double low, double lowAngle, double high, double highAngle, int depth, List<double[]> path) {
        double turn = wrap(highAngle - lowAngle);
        if (Math.abs(turn) < 0.6 || depth == 0) {
            path.add(new double[] {Math.sqrt(low * high), turn / Math.log(high / low)});
            return;
        }
        double middle = Math.sqrt(low * high), angle = determinant(0, middle)[1];
        walk(low, lowAngle, middle, angle, depth - 1, path);
        walk(middle, angle, high, highAngle, depth - 1, path);
    }

    /**
     * 工作点稳不稳：在这段频率里找长得最快的模式，没有返回 null。沿虚轴走一遍行列式，稳定的极点让相角往上走，
     * 不稳定的往下走；每个往下走的地方用牛顿法找到确切的根。
     */
    public Growth growing(double lowHertz, double highHertz) {
        if (!settled || net.devices.isEmpty()) return null;
        List<double[]> path = new ArrayList<>();
        int steps = (int) Math.ceil(40 * Math.log10(highHertz / lowHertz));
        double low = 2 * Math.PI * lowHertz, angle = determinant(0, low)[1];
        for (int step = 1; step <= steps; step++) {
            double high = 2 * Math.PI * lowHertz * Math.pow(highHertz / lowHertz, (double) step / steps);
            double next = determinant(0, high)[1];
            walk(low, angle, high, next, 24, path);
            low = high;
            angle = next;
        }
        List<double[]> dips = new ArrayList<>();
        for (int k = 0; k < path.size(); k++) {
            double slope = path.get(k)[1];
            if (slope < -0.05 && (k == 0 || path.get(k - 1)[1] >= slope) && (k == path.size() - 1 || path.get(k + 1)[1] > slope)) dips.add(path.get(k));
        }
        dips.sort((p, q) -> Double.compare(p[1], q[1]));
        Growth best = null;
        for (double[] dip : dips.subList(0, Math.min(6, dips.size()))) {
            Growth root = root(dip[0]);
            if (root != null && root.sigma > 1e-7 * root.omega && root.omega > 2 * Math.PI * lowHertz && root.omega < 2 * Math.PI * highHertz
                    && (best == null || root.sigma > best.sigma)) best = root;
        }
        return best;
    }

    /** 从虚轴上一点出发找行列式的零点。 */
    private Growth root(double start) {
        double sigma = 0, omega = start;
        for (int k = 0; k < 40; k++) {
            double step = 1e-5 * Math.hypot(sigma, omega);
            double[] here = determinant(sigma, omega), there = determinant(sigma + step, omega);
            if (Double.isInfinite(here[0]) || Double.isInfinite(there[0])) return new Growth(sigma, omega);
            double ratio = Math.exp(there[0] - here[0]), turn = there[1] - here[1];
            double dr = (ratio * Math.cos(turn) - 1) / step, di = ratio * Math.sin(turn) / step, square = dr * dr + di * di;
            if (square == 0) return null;
            double ds = -dr / square, dw = di / square;
            double longest = 0.3 * omega, length = Math.hypot(ds, dw);
            if (length > longest) {
                ds *= longest / length;
                dw *= longest / length;
            }
            sigma += ds;
            omega += dw;
            if (omega <= 0) return null;
            if (length < 1e-6 * omega) return new Growth(sigma, omega);
        }
        return null;
    }

    // ---- detection

    /** 高频幅度 re、im 加在这个元件上，各脚平均电流比平静时多出多少。 */
    private double[] extra(Placed it, double[] re, double[] im) {
        int pins = it.pins().length;
        double[] v = new double[pins], still = new double[pins];
        double swing = 0;
        for (int k = 0; k < pins; k++) {
            int node = it.pins()[k];
            v[k] = volts(node);
            for (int j = 0; j < k; j++) {
                int other = it.pins()[j];
                swing = Math.max(swing, Math.hypot((node == 0 ? 0 : re[node - 1]) - (other == 0 ? 0 : re[other - 1]),
                        (node == 0 ? 0 : im[node - 1]) - (other == 0 ? 0 : im[other - 1])));
            }
        }
        double[][] g = new double[pins][pins];
        it.device().eval(v, still, g);
        // A tiny signal is blown up to where the arithmetic sees it, and the answer brought back by the square.
        double zoom = swing <= 0 ? 0 : Math.max(1, 0.05 * it.device().curve() / swing);
        double[] sum = new double[pins];
        if (zoom == 0) return sum;
        double[] at = new double[pins], current = new double[pins];
        for (int phase = 0; phase < PHASES; phase++) {
            for (int k = 0; k < pins; k++) {
                int node = it.pins()[k];
                at[k] = v[k] + (node == 0 ? 0 : zoom * (re[node - 1] * COS[phase] - im[node - 1] * SIN[phase]));
            }
            it.device().eval(at, current, g);
            for (int k = 0; k < pins; k++) sum[k] += (current[k] - still[k]) / PHASES / (zoom * zoom);
        }
        return sum;
    }

    /**
     * 检波：信号源送出的高频幅度就是 {@link Network#setSignal} 里的数，角频率 omega，按音频 audio 起伏。
     * 返回 coil（听筒）里跟着起伏的电流，A。弱信号按平方律，强信号反复修正偏压和阻尼，趋于正比。
     */
    public double detected(double omega, double audio, int coil) {
        if (!settled) return 0;
        double[][] carrier = respond(omega, slopes);
        double[] br = new double[size], bi = new double[size];
        boolean weak = true;
        for (Placed it : net.devices) {
            for (int j = 0; j < it.pins().length; j++) {
                for (int k = 0; k < j; k++) {
                    int p = it.pins()[j], n = it.pins()[k];
                    double swing = Math.hypot((p == 0 ? 0 : carrier[0][p - 1]) - (n == 0 ? 0 : carrier[0][n - 1]),
                            (p == 0 ? 0 : carrier[1][p - 1]) - (n == 0 ? 0 : carrier[1][n - 1]));
                    weak &= swing < 0.3 * it.device().curve();
                }
            }
            double[] more = extra(it, carrier[0], carrier[1]);
            for (int k = 0; k < more.length; k++) if (it.pins()[k] > 0) br[it.pins()[k] - 1] -= more[k];
        }
        int out = net.currentOf(coil);
        double[][] heard = respond(audio, slopes, br, bi);
        double small = Math.hypot(heard[0][out], heard[1][out]);
        if (weak) return small;
        double[] at = x.clone();
        for (int round = 0; round < 6; round++) {
            Carrier now = new Carrier(carrier[0], carrier[1], audio, x);
            double[] next = at.clone();
            if (!newton(next, 1, now)) break;
            at = next;
            double[][] fresh = respond(omega, slopesAt(at, now));
            // Half way each time: the damping and the bias chase each other.
            for (int part = 0; part < 2; part++) {
                for (int k = 0; k < size; k++) carrier[part][k] = 0.5 * (carrier[part][k] + fresh[part][k]);
            }
        }
        double[] last = at.clone();
        if (newton(last, 1, new Carrier(carrier[0], carrier[1], audio, x))) at = last;
        return Math.abs(at[out] - x[out]);
    }

    /**
     * 弱信号的灵敏度随频率怎么变：每伏平方在 coil 里得到多少安。一次算好音频那一半，扫频时每点只解一次。
     */
    public java.util.function.DoubleUnaryOperator sensitivity(double audio, int coil) {
        double[][] ar = new double[size][size], ai = new double[size][size];
        stampComplex(ar, ai, 0, audio, slopes);
        for (int j = 0; j < size; j++) {
            for (int k = 0; k < j; k++) {
                double t = ar[j][k];
                ar[j][k] = ar[k][j];
                ar[k][j] = t;
                t = ai[j][k];
                ai[j][k] = ai[k][j];
                ai[k][j] = t;
            }
        }
        double[] zr = new double[size], zi = new double[size];
        zr[net.currentOf(coil)] = 1;
        eliminate(ar, ai, zr, zi);
        return omega -> {
            double[][] carrier = respond(omega, slopes);
            double re = 0, im = 0;
            for (Placed it : net.devices) {
                double[] more = extra(it, carrier[0], carrier[1]);
                for (int k = 0; k < more.length; k++) {
                    int node = it.pins()[k];
                    if (node == 0) continue;
                    re += zr[node - 1] * more[k];
                    im += zi[node - 1] * more[k];
                }
            }
            return Math.hypot(re, im);
        };
    }
}
