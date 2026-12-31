package com.trtr.circuit.solve;

/**
 * 非线性元件：给出各脚对地的电压，算出流进各脚的电流和它们对各脚电压的导数。求解器只认这一个接口。
 * 电子管在负压那一侧也有一点电流：电子离开灯丝时自带零点几伏的速度，栅极检波靠的就是它。
 */
interface Device {
    /** 电子离开热灯丝时自带的速度，折成电压。灯丝 2000 K 上下，kT/e 约 0.17 V。 */
    double EMISSION_VOLTS = 0.17;
    /** 室温下的 kT/e。 */
    double THERMAL_VOLTS = 0.0257;

    int pins();

    /** v：各脚电压。i：流进各脚的电流。g[j][k]：第 j 脚的电流对第 k 脚电压的导数。 */
    void eval(double[] v, double[] i, double[][] g);

    /** 牛顿法一步跨得太大时，把结电压往上一步拉回来。拉过返回真。 */
    default boolean limit(double[] v, double[] old) {
        return false;
    }

    /** 弯曲得最厉害的一段有多宽，V：信号比它小得多时可以只看到二次项。 */
    double curve();

    // ---- shared arithmetic

    /** exp that goes on as a straight line where it would overflow. */
    static double exp(double x) {
        return x < 60 ? Math.exp(x) : Math.exp(60) * (1 + x - 60);
    }

    /** log(1 + e^x): zero far below, x far above. */
    static double soft(double x) {
        return x > 40 ? x : Math.log1p(Math.exp(x));
    }

    static double slope(double x) {
        return x > 40 ? 1 : 1 / (1 + Math.exp(-x));
    }

    /** The junction voltage limit of SPICE (Nagel 1975). */
    static double junction(double now, double old, double thermal, double critical) {
        if (now <= critical || Math.abs(now - old) <= 2 * thermal) return now;
        if (old <= 0) return thermal * Math.log(Math.max(now / thermal, 1.0001));
        double step = 1 + (now - old) / thermal;
        return step > 0 ? old + thermal * Math.log(step) : critical;
    }

    static double critical(double thermal, double saturation) {
        return thermal * Math.log(thermal / (Math.sqrt(2) * saturation));
    }

    /** 点接触的结：I = Is (e^(V/a) - 1)。脚：阳、阴。 */
    record Junction(double saturation, double thermal) implements Device {
        @Override
        public int pins() {
            return 2;
        }

        @Override
        public void eval(double[] v, double[] i, double[][] g) {
            double x = (v[0] - v[1]) / thermal, e = exp(x);
            double slope = saturation * (x < 60 ? e : Math.exp(60)) / thermal;
            i[0] = saturation * (e - 1);
            i[1] = -i[0];
            g[0][0] = g[1][1] = slope;
            g[0][1] = g[1][0] = -slope;
        }

        @Override
        public boolean limit(double[] v, double[] old) {
            double now = v[0] - v[1], kept = junction(now, old[0] - old[1], thermal, critical(thermal, saturation));
            v[0] = v[1] + kept;
            return kept != now;
        }

        @Override
        public double curve() {
            return thermal;
        }
    }

    /** 真空二极管：I = G V^1.5（Child 1911、Langmuir 1913）。脚：屏、阴。 */
    record Diode(double perveance) implements Device {
        @Override
        public int pins() {
            return 2;
        }

        @Override
        public void eval(double[] v, double[] i, double[][] g) {
            double x = (v[0] - v[1]) / EMISSION_VOLTS, drive = EMISSION_VOLTS * soft(x);
            i[0] = perveance * drive * Math.sqrt(drive);
            i[1] = -i[0];
            double slope = 1.5 * perveance * Math.sqrt(drive) * slope(x);
            g[0][0] = g[1][1] = slope;
            g[0][1] = g[1][0] = -slope;
        }

        @Override
        public double curve() {
            return EMISSION_VOLTS;
        }
    }

    /**
     * 三极管：阴极发出的电流 G (Va + μ Vg)^1.5，屏压不到几伏就收不走。栅极比灯丝正时自己也收电子，
     * 收多少按它当成一只小二极管的屏极算。脚：屏、栅、阴。
     */
    record Triode(double perveance, double gain) implements Device {
        /** 屏压比这个低就收不全电子了，V。 */
        private static final double KNEE = 4;
        /** 栅丝只挡住这一份电子。 */
        private static final double GRID_SHARE = 0.15;

        @Override
        public int pins() {
            return 3;
        }

        @Override
        public void eval(double[] v, double[] i, double[][] g) {
            double plate = v[0] - v[2], grid = v[1] - v[2];
            double x = (plate + gain * grid) / (EMISSION_VOLTS * (1 + gain)), scale = EMISSION_VOLTS * (1 + gain);
            double drive = scale * soft(x), root = Math.sqrt(drive);
            double full = perveance * drive * root, fullSlope = 1.5 * perveance * root * slope(x);
            // The plate takes what reaches it, down to nothing as its voltage goes to zero.
            double pull = EMISSION_VOLTS * soft(plate / EMISSION_VOLTS), pullSlope = slope(plate / EMISSION_VOLTS);
            double share = 1 - Math.exp(-pull / KNEE), shareSlope = Math.exp(-pull / KNEE) / KNEE * pullSlope;
            double anode = full * share;
            double byPlate = fullSlope * share + full * shareSlope, byGrid = gain * fullSlope * share;
            double y = grid / EMISSION_VOLTS, catches = EMISSION_VOLTS * soft(y);
            double small = GRID_SHARE * perveance * Math.pow(1 + gain, 1.5);
            double current = small * catches * Math.sqrt(catches), gridSlope = 1.5 * small * Math.sqrt(catches) * slope(y);
            i[0] = anode;
            i[1] = current;
            i[2] = -anode - current;
            g[0][0] = byPlate;
            g[0][1] = byGrid;
            g[0][2] = -byPlate - byGrid;
            g[1][0] = 0;
            g[1][1] = gridSlope;
            g[1][2] = -gridSlope;
            for (int k = 0; k < 3; k++) g[2][k] = -g[0][k] - g[1][k];
        }

        @Override
        public double curve() {
            return EMISSION_VOLTS;
        }
    }

    /** 晶体管（Ebers、Moll 1954）：两个背靠背的结。PNP 是 polarity = -1。脚：集、基、发。 */
    record Transistor(double beta, double saturation, int polarity) implements Device {
        /** 倒过来用时的放大系数：合金管两头不一样大，只有一两倍。 */
        private static final double REVERSE_BETA = 2;

        @Override
        public int pins() {
            return 3;
        }

        @Override
        public void eval(double[] v, double[] i, double[][] g) {
            double be = polarity * (v[1] - v[2]) / THERMAL_VOLTS, bc = polarity * (v[1] - v[0]) / THERMAL_VOLTS;
            double forward = saturation * (exp(be) - 1), back = saturation * (exp(bc) - 1);
            double forwardSlope = saturation * (be < 60 ? exp(be) : Math.exp(60)) / THERMAL_VOLTS;
            double backSlope = saturation * (bc < 60 ? exp(bc) : Math.exp(60)) / THERMAL_VOLTS;
            i[0] = polarity * (forward - back * (1 + 1 / REVERSE_BETA));
            i[1] = polarity * (forward / beta + back / REVERSE_BETA);
            i[2] = -i[0] - i[1];
            // Slopes: the polarity enters twice and drops out.
            g[0][1] = forwardSlope - backSlope * (1 + 1 / REVERSE_BETA);
            g[0][2] = -forwardSlope;
            g[0][0] = backSlope * (1 + 1 / REVERSE_BETA);
            g[1][1] = forwardSlope / beta + backSlope / REVERSE_BETA;
            g[1][2] = -forwardSlope / beta;
            g[1][0] = -backSlope / REVERSE_BETA;
            for (int k = 0; k < 3; k++) g[2][k] = -g[0][k] - g[1][k];
        }

        @Override
        public boolean limit(double[] v, double[] old) {
            double critical = critical(THERMAL_VOLTS, saturation);
            double be = polarity * (v[1] - v[2]), bc = polarity * (v[1] - v[0]);
            double keptE = junction(be, polarity * (old[1] - old[2]), THERMAL_VOLTS, critical);
            double keptC = junction(bc, polarity * (old[1] - old[0]), THERMAL_VOLTS, critical);
            v[2] = v[1] - polarity * keptE;
            v[0] = v[1] - polarity * keptC;
            return keptE != be || keptC != bc;
        }

        @Override
        public double curve() {
            return THERMAL_VOLTS;
        }
    }
}
