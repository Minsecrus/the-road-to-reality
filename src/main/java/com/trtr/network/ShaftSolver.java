package com.trtr.network;

import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * 由皮带连着的几根轴，一秒之后各转多快。
 *
 * <p>每根轴：惯量 × 转速的变化 = 动力 − 阻力 ± 皮带拉力，其中的力都按这一秒末的转速取（后向欧拉）。轻的轴一秒里就转到平衡点，
 * 用秒初的力去推会一步冲过头，再弹回来，越弹越大；按秒末取就不会，而且只会多耗、绝不会多出能量。
 *
 * <p>阻力越快越大（或不变），动力越快越小，所以解只有一个；用牛顿法找，沿每一步走到力互相抵消的地方为止。
 */
final class ShaftSolver {
    /**
     * 一条皮带。带速 = 轴速 × radius（已乘上齿比）；带速差不到 creep 时拉力和它成正比，超过就打滑，拉力停在 pull。
     * leaving 是力离开这根轴之前已经损失在齿轮里的倍数（≥ 1）。
     */
    record Belt(int a, int b, double radiusA, double radiusB, double pull, double creep, double leavingA, double leavingB) {
        double slip(double[] speed) {
            return radiusA * speed[a] - radiusB * speed[b];
        }

        /** 拉力，N：正的是 a 带着 b。 */
        double force(double slip) {
            return pull * Math.max(-1, Math.min(1, slip / creep));
        }
    }

    private static final int MAX_ROUNDS = 80;
    private static final double TOLERANCE = 1e-7;

    /**
     * @param inertia 每根轴的惯量，折到基准转速
     * @param start   秒初的转速
     * @param resist  每根轴在某一转速下的净阻力矩：阻力减动力，随转速不减
     */
    static double[] solve(double[] inertia, double[] start, DoubleUnaryOperator[] resist, List<Belt> belts) {
        int n = inertia.length;
        double[] speed = start.clone();
        double[] off = residual(inertia, start, resist, belts, speed);
        for (int round = 0; round < MAX_ROUNDS && worst(off) > TOLERANCE; round++) {
            double[] slope = new double[n];
            for (int i = 0; i < n; i++) {
                double h = 1e-7 * (1 + Math.abs(speed[i]));
                slope[i] = inertia[i] + Math.max(0, (resist[i].applyAsDouble(speed[i] + h) - resist[i].applyAsDouble(speed[i])) / h);
            }
            double[] step = descend(slope, belts, speed, off);
            // Along the step the forces first pull on and then push back: go where they cancel, or all the way.
            double[] from = speed;
            double low = 0, high = 1;
            speed = along(from, step, 1);
            off = residual(inertia, start, resist, belts, speed);
            if (dot(off, step) > 0) {
                for (int half = 0; half < 40 && high - low > 1e-9 * high; half++) {
                    double middle = (low + high) / 2;
                    speed = along(from, step, middle);
                    off = residual(inertia, start, resist, belts, speed);
                    if (dot(off, step) > 0) high = middle;
                    else low = middle;
                }
            }
        }
        return speed;
    }

    private static double[] along(double[] from, double[] step, double reach) {
        double[] to = new double[from.length];
        for (int i = 0; i < to.length; i++) to[i] = from[i] + reach * step[i];
        return to;
    }

    private static double dot(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += a[i] * b[i];
        return sum;
    }

    private static double[] residual(double[] inertia, double[] start, DoubleUnaryOperator[] resist, List<Belt> belts, double[] speed) {
        double[] off = new double[speed.length];
        for (int i = 0; i < off.length; i++) off[i] = inertia[i] * (speed[i] - start[i]) + resist[i].applyAsDouble(speed[i]);
        for (Belt belt : belts) {
            double force = belt.force(belt.slip(speed));
            off[belt.a] += force * belt.radiusA * (force > 0 ? belt.leavingA : 1);
            off[belt.b] -= force * belt.radiusB * (force < 0 ? belt.leavingB : 1);
        }
        return off;
    }

    private static double worst(double[] off) {
        double worst = 0;
        for (double value : off) worst = Math.max(worst, Math.abs(value));
        return worst;
    }

    /** 解（对角 + 每条没打滑的皮带）·step = −off，共轭梯度。 */
    private static double[] descend(double[] slope, List<Belt> belts, double[] speed, double[] off) {
        int n = slope.length;
        double[] full = slope.clone();
        double[] stiff = new double[belts.size()];
        for (int i = 0; i < stiff.length; i++) {
            Belt belt = belts.get(i);
            stiff[i] = Math.abs(belt.slip(speed)) < belt.creep ? belt.pull / belt.creep : 0;
            if (belt.a != belt.b) {
                full[belt.a] += stiff[i] * belt.radiusA * belt.radiusA;
                full[belt.b] += stiff[i] * belt.radiusB * belt.radiusB;
            }
        }
        double[] step = new double[n];
        double[] rest = new double[n];
        double[] search = new double[n];
        double size = 0;
        for (int i = 0; i < n; i++) {
            rest[i] = -off[i];
            search[i] = rest[i] / full[i];
            size += rest[i] * search[i];
        }
        double enough = size * 1e-24;
        for (int round = 0; round < 4 * n + 4 && size > enough; round++) {
            double[] image = new double[n];
            for (int i = 0; i < n; i++) image[i] = slope[i] * search[i];
            for (int i = 0; i < stiff.length; i++) {
                if (stiff[i] == 0) continue;
                Belt belt = belts.get(i);
                double pull = stiff[i] * belt.slip(search);
                image[belt.a] += pull * belt.radiusA;
                image[belt.b] -= pull * belt.radiusB;
            }
            double along = 0;
            for (int i = 0; i < n; i++) along += search[i] * image[i];
            double length = size / along;
            double next = 0;
            for (int i = 0; i < n; i++) {
                step[i] += length * search[i];
                rest[i] -= length * image[i];
                next += rest[i] * rest[i] / full[i];
            }
            for (int i = 0; i < n; i++) search[i] = rest[i] / full[i] + next / size * search[i];
            size = next;
        }
        return step;
    }

    private ShaftSolver() {}
}
