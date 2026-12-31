package com.trtr.circuit.solve;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * 一张电路：节点编号，元件接在节点之间。节点 0 是地。纯数值，不知道有 Minecraft。
 * 怎么算见 {@link Solver}（工作点、小信号、检波）和 {@link Transient}（逐步算波形）。
 *
 * <p>未知数是各节点电压，加上每只线圈里的电流（改进节点法，Ho、Ruehli、Brennan 1975）。
 */
public final class Network {
    public static final int GROUND = 0;
    /** 一张板子最多这么大：再多就不算了，免得有人拿它拖慢服务器。 */
    public static final int MAX_UNKNOWNS = 90;

    static final class Conductance {
        final int p, n;
        double siemens;

        Conductance(int p, int n, double siemens) {
            this.p = p;
            this.n = n;
            this.siemens = siemens;
        }
    }

    record Capacitor(int p, int n, double farads) {}

    /** current：它的电流在未知数里排第几。 */
    record Coil(int p, int n, double henries, double ohms) {}

    /** 有内阻的电压源，折成电流源和电导。wave 不为空时逐步算波形用它。 */
    static final class Source {
        final int p, n;
        double volts, siemens;
        /** 小信号分析里它送出的幅度。 */
        double signal;
        DoubleUnaryOperator wave;

        Source(int p, int n, double volts, double ohms) {
            this.p = p;
            this.n = n;
            this.volts = volts;
            this.siemens = 1 / ohms;
        }
    }

    record Placed(Device device, int[] pins) {}

    /** 继电器：线圈电流过了 pull 就吸上，掉到一半以下才放开。 */
    static final class Relay {
        final int coil, make, breaks;
        final double pull;
        boolean pulled;

        Relay(int coil, int make, int breaks, double pull) {
            this.coil = coil;
            this.make = make;
            this.breaks = breaks;
            this.pull = pull;
        }
    }

    /** 触点合上和断开时的电阻，Ω。 */
    public static final double CLOSED = 0.05, OPEN = 1e10;
    /** 放开的电流与吸上的电流之比：铁芯吸上以后气隙小了，用不着那么大的电流。 */
    static final double RELEASE = 0.5;

    int nodes = 1;
    final List<Conductance> conductances = new ArrayList<>();
    final List<Capacitor> capacitors = new ArrayList<>();
    final List<Coil> coils = new ArrayList<>();
    final List<Source> sources = new ArrayList<>();
    final List<Placed> devices = new ArrayList<>();
    final List<Relay> relays = new ArrayList<>();
    /** 线圈两两之间的互感，H；只存 i < j 的。 */
    private final List<double[]> couplings = new ArrayList<>();
    private double[][] inductance;

    public int node() {
        return nodes++;
    }

    public int nodes() {
        return nodes;
    }

    public int unknowns() {
        return nodes - 1 + coils.size();
    }

    public boolean tooBig() {
        return unknowns() > MAX_UNKNOWNS;
    }

    /** 第几个未知数是这个节点的电压；地是 -1。 */
    static int at(int node) {
        return node - 1;
    }

    int currentOf(int coil) {
        return nodes - 1 + coil;
    }

    public int resistor(int p, int n, double ohms) {
        conductances.add(new Conductance(p, n, 1 / Math.max(ohms, 1e-3)));
        return conductances.size() - 1;
    }

    public void setResistance(int resistor, double ohms) {
        conductances.get(resistor).siemens = 1 / Math.max(ohms, 1e-3);
    }

    public int capacitor(int p, int n, double farads) {
        capacitors.add(new Capacitor(p, n, Math.max(farads, 1e-15)));
        return capacitors.size() - 1;
    }

    public int coil(int p, int n, double henries, double ohms) {
        coils.add(new Coil(p, n, Math.max(henries, 1e-12), Math.max(ohms, 1e-3)));
        inductance = null;
        return coils.size() - 1;
    }

    /** 两只线圈挨着：耦合系数 k，反着接的时候取负。 */
    public void couple(int first, int second, double k) {
        double mutual = Math.clamp(k, -0.995, 0.995) * Math.sqrt(coils.get(first).henries() * coils.get(second).henries());
        couplings.add(new double[] {first, second, mutual});
        inductance = null;
    }

    double[][] inductance() {
        if (inductance == null) {
            int n = coils.size();
            double[][] table = new double[n][n];
            for (int i = 0; i < n; i++) table[i][i] = coils.get(i).henries();
            for (double[] pair : couplings) {
                table[(int) pair[0]][(int) pair[1]] += pair[2];
                table[(int) pair[1]][(int) pair[0]] += pair[2];
            }
            inductance = table;
        }
        return inductance;
    }

    public int source(int p, int n, double volts, double ohms) {
        sources.add(new Source(p, n, volts, Math.max(ohms, 1e-3)));
        return sources.size() - 1;
    }

    public void setVolts(int source, double volts) {
        sources.get(source).volts = volts;
    }

    public void setSourceOhms(int source, double ohms) {
        sources.get(source).siemens = 1 / Math.max(ohms, 1e-3);
    }

    public void setSignal(int source, double volts) {
        sources.get(source).signal = volts;
    }

    public void setWave(int source, DoubleUnaryOperator wave) {
        sources.get(source).wave = wave;
    }

    /** 矿石检波器、半导体二极管。series 是体电阻，不为零时多一个节点。 */
    public int junction(int anode, int cathode, double saturation, double thermal, double series) {
        int inner = anode;
        if (series > 1e-3) {
            inner = node();
            resistor(anode, inner, series);
        }
        devices.add(new Placed(new Device.Junction(Math.max(saturation, 1e-18), Math.max(thermal, 0.01)), new int[] {inner, cathode}));
        return devices.size() - 1;
    }

    public int vacuumDiode(int anode, int cathode, double perveance) {
        devices.add(new Placed(new Device.Diode(perveance), new int[] {anode, cathode}));
        return devices.size() - 1;
    }

    public int triode(int anode, int grid, int cathode, double perveance, double gain) {
        devices.add(new Placed(new Device.Triode(perveance, Math.max(gain, 0.1)), new int[] {anode, grid, cathode}));
        return devices.size() - 1;
    }

    /** beta 取负是 PNP。 */
    public int transistor(int collector, int base, int emitter, double beta, double saturation) {
        devices.add(new Placed(new Device.Transistor(Math.max(Math.abs(beta), 0.1), Math.max(saturation, 1e-18), beta < 0 ? -1 : 1),
                new int[] {collector, base, emitter}));
        return devices.size() - 1;
    }

    public int relay(int coilP, int coilN, int common, int make, int breaks, double pull, double ohms, double henries) {
        int coil = coil(coilP, coilN, henries, ohms);
        int closing = resistor(common, make, OPEN), opening = resistor(common, breaks, CLOSED);
        relays.add(new Relay(coil, closing, opening, pull));
        return relays.size() - 1;
    }

    public boolean pulled(int relay) {
        return relays.get(relay).pulled;
    }

    public int relays() {
        return relays.size();
    }

    public void setPulled(int relay, boolean pulled) {
        Relay it = relays.get(relay);
        it.pulled = pulled;
        setResistance(it.make, pulled ? CLOSED : OPEN);
        setResistance(it.breaks, pulled ? OPEN : CLOSED);
    }

    /** 按线圈里的电流拨一遍继电器。有动的返回真。 */
    boolean switchRelays(double[] x) {
        boolean moved = false;
        for (int index = 0; index < relays.size(); index++) {
            Relay relay = relays.get(index);
            double current = Math.abs(x[currentOf(relay.coil)]);
            boolean wanted = current >= relay.pull * (relay.pulled ? RELEASE : 1);
            if (wanted != relay.pulled) {
                setPulled(index, wanted);
                moved = true;
            }
        }
        return moved;
    }

    static double volts(double[] x, int node) {
        return node == 0 ? 0 : x[node - 1];
    }

    // ---- stamping: real matrix a, right side b

    static void conduct(double[][] a, int p, int n, double siemens) {
        if (p > 0) a[p - 1][p - 1] += siemens;
        if (n > 0) a[n - 1][n - 1] += siemens;
        if (p > 0 && n > 0) {
            a[p - 1][n - 1] -= siemens;
            a[n - 1][p - 1] -= siemens;
        }
    }

    /** 电流 amperes 从 n 流进 p。 */
    static void inject(double[] b, int p, int n, double amperes) {
        if (p > 0) b[p - 1] += amperes;
        if (n > 0) b[n - 1] -= amperes;
    }

    /** 漏电：每个节点对地 10^-12 S，悬空的脚才有个电压。 */
    static final double LEAK = 1e-12;

    /** 电阻、电源、漏电和线圈的接法：三种分析都一样的部分。scale 是电源升到了几分之几。 */
    void stampFixed(double[][] a, double[] b, double scale, double time) {
        for (int node = 1; node < nodes; node++) a[node - 1][node - 1] += LEAK;
        for (Conductance it : conductances) conduct(a, it.p, it.n, it.siemens);
        for (Source it : sources) {
            conduct(a, it.p, it.n, it.siemens);
            double volts = Double.isNaN(time) || it.wave == null ? it.volts : it.wave.applyAsDouble(time);
            inject(b, it.p, it.n, volts * scale * it.siemens);
        }
        for (int index = 0; index < coils.size(); index++) {
            Coil coil = coils.get(index);
            int row = currentOf(index);
            if (coil.p() > 0) {
                a[coil.p() - 1][row] += 1;
                a[row][coil.p() - 1] += 1;
            }
            if (coil.n() > 0) {
                a[coil.n() - 1][row] -= 1;
                a[row][coil.n() - 1] -= 1;
            }
        }
    }

    /** 电源此刻送出的电流，A（从正端流出为正）。 */
    public double sourceCurrent(double[] x, int source) {
        Source it = sources.get(source);
        return (it.volts - (volts(x, it.p) - volts(x, it.n))) * it.siemens;
    }

    static void clear(double[][] a, double[] b) {
        for (double[] row : a) Arrays.fill(row, 0);
        Arrays.fill(b, 0);
    }

    /** 高斯消去，选列主元。a、b 都被改掉，答案留在 b。奇异时返回假。 */
    static boolean solve(double[][] a, double[] b) {
        int n = b.length;
        for (int column = 0; column < n; column++) {
            int pivot = column;
            double best = Math.abs(a[column][column]);
            for (int row = column + 1; row < n; row++) {
                double size = Math.abs(a[row][column]);
                if (size > best) {
                    best = size;
                    pivot = row;
                }
            }
            if (!(best > 1e-30)) return false;
            if (pivot != column) {
                double[] line = a[pivot];
                a[pivot] = a[column];
                a[column] = line;
                double right = b[pivot];
                b[pivot] = b[column];
                b[column] = right;
            }
            double[] top = a[column];
            for (int row = column + 1; row < n; row++) {
                double[] line = a[row];
                if (line[column] == 0) continue;
                double factor = line[column] / top[column];
                for (int k = column + 1; k < n; k++) line[k] -= factor * top[k];
                b[row] -= factor * b[column];
            }
        }
        for (int row = n - 1; row >= 0; row--) {
            double sum = b[row];
            double[] line = a[row];
            for (int k = row + 1; k < n; k++) sum -= line[k] * b[k];
            b[row] = sum / line[row];
        }
        return true;
    }
}
