package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 管子里过多少水（docs/058 管路）。纯数值，不依赖 Minecraft。
 *
 * <p>水头损失用 Hazen–Williams 公式：h = 10.67·L·Q^1.852 ∕ (C^1.852·D^4.87)，C 是管壁的光滑程度，给水工程一百年来都用它。
 * 弯头、三通、半开的阀折成多长的直管（几倍管径）。h 用格（米），流量用每游戏秒多少毫桶，换算走 {@link WaterScale}。
 *
 * <p>{@link Net} 解一张管网：各处的水头由流进流出相等定下来，这就是水往哪条支管走得多的答案。
 */
public final class PipeFlow {
    private static final double POWER = 1.852;
    /** 直角弯、三通侧流相当于多长的直管，几倍管径。 */
    public static final double BEND_DIAMETERS = 30, TEE_DIAMETERS = 60;
    /** 全开的截止阀相当于三百四十倍管径长的直管（Crane TP-410）：水在阀里要拐两个弯。调得了流量的是它，闸阀只管开关。 */
    private static final double VALVE_DIAMETERS = 340;
    /** 虹吸、吸水管里的水被大气压托着，理论上十米出头，漏气和汽化让实际只有七米上下。 */
    public static final double SIPHON = 7;
    /** 一个大气压托得起的水柱，米。 */
    public static final double ATMOSPHERE = 10.33;
    /** 老式活塞泵进口要留三米水头才不汽蚀：阀、弯道和活塞加速都从这里扣。 */
    public static final double PUMP_NPSH = 3;

    /** 一种管子：内径（米）和 Hazen–Williams 的 C。 */
    public record Bore(double diameter, double smoothness) {
        /** 这种管子 metres 米长的阻力：h（格）= 阻力 × 流量（mB/秒）^1.852。 */
        public double resistance(double metres) {
            return 10.67 * metres / (Math.pow(smoothness, POWER) * Math.pow(diameter, 4.87)) * Math.pow(WaterScale.cubicMetresPerSecond(1), POWER);
        }

        /** 几倍管径长的一段（弯头、三通、阀）。 */
        public double fitting(double diameters) {
            return resistance(diameters * diameter);
        }
    }

    /** 阀开着 opening（0～1）相当于多长的直管，几倍管径。阀芯提起几成，口子就开几成；损失同口子的平方成反比。 */
    public static double valveDiameters(double opening) {
        return VALVE_DIAMETERS / Math.pow(Math.max(0.01, opening), 2);
    }

    /** 这么大的阻力、这么高的落差，过多少水，mB/秒。铺管之前就能这样算。 */
    public static double flow(double head, double resistance) {
        return head <= 0 ? 0 : Math.pow(head / resistance, 1 / POWER);
    }

    public static double loss(double milliBuckets, double resistance) {
        return resistance * Math.pow(Math.max(0, milliBuckets), POWER);
    }

    /** 水温 temperatureK 时水自己要化成汽的压力，折成水柱，米（Magnus 公式）。热水吸不高就是因为它。 */
    public static double vapourHead(double temperatureK) {
        double celsius = temperatureK - 273.15;
        return 610.94 * Math.exp(17.625 * celsius / (celsius + 243.04)) / WaterScale.WEIGHT;
    }

    /** y 高处的大气托得起多高的水柱。原版的山竖着压扁到六分之一，气压跟着六倍地降（标高 8400 米）。 */
    public static double airHead(double blocksAboveSea) {
        return ATMOSPHERE * Math.exp(-6 * Math.max(0, blocksAboveSea) / 8400);
    }

    /** 泵进口还剩 spare 米水头时吸得上几成：够 {@link #PUMP_NPSH} 是一，到零就全是汽，一点也上不来。 */
    public static double suction(double spare) {
        return Math.max(0, Math.min(1, spare / PUMP_NPSH));
    }

    // ---- 管网

    /** 一张网：定水头的点（源头的液面、各个进水口）、管子交汇的点，和它们之间的管。 */
    public static final class Net {
        private record Link(int from, int to, double resistance, double carried, boolean oneWay, double pumped) {}

        private final List<Double> fixed = new ArrayList<>();
        private final List<Link> links = new ArrayList<>();
        private double[] heads;
        private double[] flows;

        /** 水头定了的一点。 */
        public int fixed(double head) {
            fixed.add(head);
            return fixed.size() - 1;
        }

        /** 管子交汇的一点。 */
        public int joint() {
            fixed.add(Double.NaN);
            return fixed.size() - 1;
        }

        /** from 和 to 之间的一段管。carried：别的源头这一秒已经在里面走着的水；oneWay：只许从 from 往 to 流。 */
        public int pipe(int from, int to, double resistance, double carried, boolean oneWay) {
            links.add(new Link(from, to, Math.max(1e-12, resistance), Math.max(0, carried), oneWay, Double.NaN));
            return links.size() - 1;
        }

        /** 带着泵的一段：转多快就推多少，不管对面多高。 */
        public int pump(int from, int to, double milliBuckets) {
            links.add(new Link(from, to, 0, 0, true, milliBuckets));
            return links.size() - 1;
        }

        public double head(int node) {
            return heads[node];
        }

        /** 这段管里流过多少，mB/秒；从 to 倒流向 from 是负的。 */
        public double flow(int link) {
            return flows[link];
        }

        /**
         * 各点水头不断修正，直到每个交汇点流进的等于流出的（Newton 法，走得过头就减半）。
         * 网里每段管流量都随落差单调增加，所以只有一个解。
         */
        public void solve() {
            int nodes = fixed.size();
            heads = new double[nodes];
            int[] unknown = new int[nodes];
            Arrays.fill(unknown, -1);
            int count = 0;
            double sum = 0;
            int known = 0;
            for (int i = 0; i < nodes; i++) {
                if (Double.isNaN(fixed.get(i))) {
                    unknown[i] = count++;
                } else {
                    heads[i] = fixed.get(i);
                    sum += heads[i];
                    known++;
                }
            }
            for (int i = 0; i < nodes; i++) if (unknown[i] >= 0) heads[i] = known == 0 ? 0 : sum / known;
            flows = new double[links.size()];
            double error = imbalance(unknown, new double[count]);
            for (int round = 0; round < 60 && count > 0 && error > 1e-6; round++) {
                double[] surplus = new double[count];
                imbalance(unknown, surplus);
                double[] step = correction(unknown, count, surplus);
                double[] before = heads.clone();
                double share = 1;
                boolean better = false;
                for (int halving = 0; halving < 64 && !better; halving++, share /= 2) {
                    for (int i = 0; i < nodes; i++) if (unknown[i] >= 0) heads[i] = before[i] + share * step[unknown[i]];
                    double now = imbalance(unknown, surplus);
                    if (now < error) {
                        error = now;
                        better = true;
                    }
                }
                if (!better) {
                    heads = before; // as close as rounding lets it come
                    imbalance(unknown, surplus);
                    break;
                }
            }
        }

        private double through(Link link, double drop) {
            if (!Double.isNaN(link.pumped)) return link.pumped;
            if (drop < 0 && link.oneWay) return 1e-9 * drop; // a flap valve, tight but for a trace that keeps the sums solvable
            double size = Math.abs(drop);
            if (size < SMALL) return drop * through(link.resistance, link.carried, SMALL) / SMALL;
            return Math.signum(drop) * through(link.resistance, link.carried, size);
        }

        private static final double SMALL = 1e-6;

        /** 管里已经走着 carried 时，再多给 drop 的落差能多过多少。 */
        private static double through(double resistance, double carried, double drop) {
            return carried <= 0 ? Math.pow(drop / resistance, 1 / POWER)
                    : Math.pow(drop / resistance + Math.pow(carried, POWER), 1 / POWER) - carried;
        }

        /** 各交汇点多出来的水；返回总的不平。 */
        private double imbalance(int[] unknown, double[] surplus) {
            Arrays.fill(surplus, 0);
            for (int i = 0; i < links.size(); i++) {
                Link link = links.get(i);
                flows[i] = through(link, heads[link.from] - heads[link.to]);
                if (unknown[link.from] >= 0) surplus[unknown[link.from]] -= flows[i];
                if (unknown[link.to] >= 0) surplus[unknown[link.to]] += flows[i];
            }
            double total = 0;
            for (double each : surplus) total += each * each;
            return Math.sqrt(total);
        }

        /** 解对称正定的线性方程组（Cholesky）：管网里交汇点通常只有几个。 */
        private double[] correction(int[] unknown, int count, double[] surplus) {
            double[][] matrix = new double[count][count];
            for (int i = 0; i < count; i++) matrix[i][i] = 1e-9;
            for (Link link : links) {
                if (!Double.isNaN(link.pumped)) continue;
                double drop = heads[link.from] - heads[link.to];
                double wide = Math.max(1e-5, Math.abs(drop) * 1e-3);
                double slope = Math.max(1e-9, (through(link, drop + wide) - through(link, drop - wide)) / (2 * wide));
                int a = unknown[link.from];
                int b = unknown[link.to];
                if (a >= 0) matrix[a][a] += slope;
                if (b >= 0) matrix[b][b] += slope;
                if (a >= 0 && b >= 0) {
                    matrix[a][b] -= slope;
                    matrix[b][a] -= slope;
                }
            }
            double[] x = surplus.clone();
            for (int i = 0; i < count; i++) {
                for (int j = 0; j <= i; j++) {
                    double value = matrix[i][j];
                    for (int k = 0; k < j; k++) value -= matrix[i][k] * matrix[j][k];
                    matrix[i][j] = i == j ? Math.sqrt(Math.max(1e-12, value)) : value / matrix[j][j];
                }
            }
            for (int i = 0; i < count; i++) {
                for (int k = 0; k < i; k++) x[i] -= matrix[i][k] * x[k];
                x[i] /= matrix[i][i];
            }
            for (int i = count - 1; i >= 0; i--) {
                for (int k = i + 1; k < count; k++) x[i] -= matrix[k][i] * x[k];
                x[i] /= matrix[i][i];
            }
            return x;
        }
    }

    private PipeFlow() {}
}
