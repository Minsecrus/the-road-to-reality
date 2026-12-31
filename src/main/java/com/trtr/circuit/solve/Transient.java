package com.trtr.circuit.solve;

import com.trtr.circuit.solve.Network.Capacitor;
import com.trtr.circuit.solve.Network.Coil;

/**
 * 逐步算波形。每步用上一步的电荷和磁通推下一步，非线性元件每步迭代几次。
 * theta 0.5 是梯形法，不凭空损耗，用来看振荡；1 是后向欧拉，步子大也不发散，用来等定时器。
 */
public final class Transient {
    private static final int MAX_ITERATIONS = 30;

    private final Network net;
    private final double h, theta;
    private final int size;
    private double[] x;
    private final double[] charge, capacitorCurrent, coilVolts;
    private final double[][] a;
    private final double[][] old;
    private double time;
    private long solves;
    private boolean failed;

    /** 从 start（{@link Solver#state}）出发；start 为空就从一切为零、刚合上电源的一刻出发。 */
    public Transient(Network net, double[] start, double h, double theta) {
        this.net = net;
        this.h = h;
        this.theta = theta;
        this.size = net.unknowns();
        this.x = start == null ? new double[size] : start.clone();
        this.a = new double[size][size];
        this.charge = new double[net.capacitors.size()];
        this.capacitorCurrent = new double[charge.length];
        this.coilVolts = new double[net.coils.size()];
        this.old = new double[net.devices.size()][];
        for (int d = 0; d < old.length; d++) {
            int[] pins = net.devices.get(d).pins();
            old[d] = new double[pins.length];
            for (int k = 0; k < pins.length; k++) old[d][k] = Network.volts(x, pins[k]);
        }
        for (int k = 0; k < charge.length; k++) {
            Capacitor it = net.capacitors.get(k);
            charge[k] = Network.volts(x, it.p()) - Network.volts(x, it.n());
        }
    }

    public double time() {
        return time;
    }

    /** 迭代总次数：工作量的尺子。 */
    public long solves() {
        return solves;
    }

    /** 有一步没算出来。 */
    public boolean failed() {
        return failed;
    }

    public double volts(int node) {
        return Network.volts(x, node);
    }

    public double coilCurrent(int coil) {
        return x[net.currentOf(coil)];
    }

    public double sourceCurrent(int source) {
        return net.sourceCurrent(x, source);
    }

    /** 各电容上的电压、各线圈里的电流：存起来，下次从这里接着算。 */
    public double[] memory() {
        double[] memory = new double[charge.length + coilVolts.length];
        System.arraycopy(charge, 0, memory, 0, charge.length);
        for (int k = 0; k < coilVolts.length; k++) memory[charge.length + k] = coilCurrent(k);
        return memory;
    }

    public void restore(double[] memory) {
        if (memory.length != charge.length + coilVolts.length) return;
        System.arraycopy(memory, 0, charge, 0, charge.length);
        for (int k = 0; k < coilVolts.length; k++) x[net.currentOf(k)] = memory[charge.length + k];
    }

    /** 给一只电容充上电，起振用。 */
    public void nudge(int capacitor, double volts) {
        charge[capacitor] += volts;
    }

    public boolean step() {
        time += h;
        double[][] henries = net.inductance();
        double[] b = new double[size];
        double[] before = x.clone();
        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++) {
            solves++;
            Network.clear(a, b);
            net.stampFixed(a, b, 1, time);
            for (int k = 0; k < charge.length; k++) {
                Capacitor it = net.capacitors.get(k);
                double siemens = it.farads() / (theta * h);
                Network.conduct(a, it.p(), it.n(), siemens);
                Network.inject(b, it.p(), it.n(), siemens * charge[k] + (1 - theta) / theta * capacitorCurrent[k]);
            }
            for (int k = 0; k < coilVolts.length; k++) {
                Coil coil = net.coils.get(k);
                int row = net.currentOf(k);
                a[row][row] -= coil.ohms();
                double right = -(1 - theta) / theta * coilVolts[k];
                for (int j = 0; j < henries.length; j++) {
                    if (henries[k][j] == 0) continue;
                    double ohms = henries[k][j] / (theta * h);
                    a[row][net.currentOf(j)] -= ohms;
                    right -= ohms * before[net.currentOf(j)];
                }
                b[row] += right;
            }
            boolean limited = Solver.stampDevices(net, a, b, x, old, true);
            if (!Network.solve(a, b)) {
                failed = true;
                return false;
            }
            double worst = 0;
            for (int k = 0; k < size; k++) {
                if (Double.isNaN(b[k])) {
                    failed = true;
                    return false;
                }
                worst = Math.max(worst, Math.abs(b[k] - x[k]) / ((k < net.nodes() - 1 ? 1e-5 : 1e-9) + 1e-5 * Math.abs(b[k])));
            }
            double[] swap = x;
            x = b;
            b = swap;
            if (net.devices.isEmpty() || worst < 1 && !limited) break;
        }
        for (int k = 0; k < charge.length; k++) {
            Capacitor it = net.capacitors.get(k);
            double now = Network.volts(x, it.p()) - Network.volts(x, it.n());
            capacitorCurrent[k] = it.farads() / (theta * h) * (now - charge[k]) - (1 - theta) / theta * capacitorCurrent[k];
            charge[k] = now;
        }
        for (int k = 0; k < coilVolts.length; k++) {
            Coil coil = net.coils.get(k);
            coilVolts[k] = Network.volts(x, coil.p()) - Network.volts(x, coil.n()) - coil.ohms() * coilCurrent(k);
        }
        // An armature takes some milliseconds to move: one throw to a step.
        net.switchRelays(x);
        return true;
    }
}
