package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

/**
 * 直拉单晶（Czochralski 1918；锗 Teal, Little 1950，硅 Teal, Buehler 1952）：籽晶浸进熔体，一边转一边往上提。
 *
 * <p>粗细不能直接定，是热平衡的结果。结晶放出的热只能顺着晶体往上走，所以拉得快、熔体热，晶体就细；慢了、凉了就粗：
 * <pre>直径 = (1.5 ÷ (拉速 + 0.15 × 过热度))²    直径 1 是正好，拉速 mm/min，过热度 K</pre>
 * （最大拉速与半径的平方根成反比，Billig 1955。）液面一路往下沉，坩埚壁露出来的越来越多，熔体越来越热，加热要跟着往回调。
 */
public final class CrystalPull {
    public static final double SPEED_MIN = 0.5;
    public static final double SPEED_MAX = 2.5;
    public static final double SPEED_STEP = 0.25;
    public static final double HEAT_MIN = -4;
    public static final double HEAT_MAX = 14;
    public static final double HEAT_STEP = 1;
    private static final double SPEED_AT_ZERO = 1.5;
    private static final double SPEED_PER_KELVIN = 0.15;
    /** 整锅拉完，液面下沉让熔体多热这么多 K。 */
    private static final double DRIFT_K = 8;
    /** 直径 1、拉速 1 mm/min 时几秒长一段。真实里一段一厘米要十来分钟，时间压缩了。 */
    private static final double SECONDS_PER_CELL = 12;
    /** 够得着切片的粗细；外面的切掉回炉。 */
    public static final double THIN = 0.7;
    public static final double THICK = 1.5;
    /** 粗到碰上坩埚壁，沿壁乱长，从此是多晶。 */
    public static final double SPREAD = 2.4;
    /** 细到这样就从液面上断开。 */
    public static final double PARTED = 0.2;
    /** 缩颈（Dash 1958）：开头先拉一段细颈，籽晶带来的位错顺着滑移面从侧面走光。 */
    public static final double NECK = 0.5;
    public static final double NECK_SECONDS = 10;
    /** 熔体里贴着界面那一层：晶体在转，比区熔薄得多。s/cm。 */
    private static final double FILM = 200;
    /** 剩这么一点就拉不起来了，留在坩埚里。 */
    private static final double HEEL = 1;

    public enum State { GROWING, DONE, PARTED_OFF }

    public final Semiconductor material;
    public final double charged;
    private final double[] solute;
    private final List<Trace> grown = new ArrayList<>();
    private double melt;
    private double offset;
    private double diameter;
    private double neck;
    private double fraction;
    private double[] setting = new double[Dopant.values().length];
    private double[] cropped = new double[Dopant.values().length];
    private boolean single;
    private double dislocations;
    private double wasted;
    private double seconds;
    private State state = State.GROWING;

    /** 熔体：cells 段料、各种杂质的总量（浓度 × 段数）。 */
    public CrystalPull(Semiconductor material, double cells, double[] solute, boolean seedSingle, double seedDislocations, double offset) {
        this.material = material;
        this.charged = cells;
        this.melt = cells;
        this.solute = solute.clone();
        this.single = seedSingle;
        this.dislocations = seedDislocations;
        this.offset = offset;
        this.diameter = 0.3; // the seed itself is thin
    }

    public State state() { return state; }
    public double diameter() { return diameter; }
    public double melt() { return melt; }
    public double offset() { return offset; }
    public int cells() { return grown.size(); }
    public boolean single() { return single; }
    public double dislocations() { return dislocations; }

    /** 拉完了几成。 */
    public double progress() {
        return 1 - melt / charged;
    }

    public static double target(double speed, double offset) {
        double pull = speed + SPEED_PER_KELVIN * offset;
        return pull <= 0.3 ? 25 : Math.pow(SPEED_AT_ZERO / pull, 2);
    }

    /** 走一秒。speed、heat 是两只旋钮。 */
    public void step(double speed, double heat) {
        if (state != State.GROWING) return;
        seconds++;
        offset += (heat + DRIFT_K * progress() + 0.4 * Math.sin(seconds / 11) - offset) * 0.12;
        double before = diameter;
        diameter += (Math.min(3, target(speed, offset)) - diameter) * 0.12;
        if (diameter <= PARTED) {
            state = State.PARTED_OFF;
            return;
        }
        if (diameter < NECK) {
            if (single && grown.isEmpty() && ++neck >= NECK_SECONDS) dislocations = 0;
        } else if (single) {
            // Every lurch in the diameter is a jolt of heat, and the crystal slips.
            double jolt = Math.abs(diameter - before);
            if (jolt > 0.06 && !grown.isEmpty()) dislocations += 3e3 * (jolt - 0.06) / 0.06;
        }
        if (diameter >= SPREAD) {
            single = false;
            dislocations = Crystal.POLY;
        }
        double volume = Math.min(melt - HEEL, speed * diameter * diameter / SECONDS_PER_CELL);
        double cm = speed / 600; // mm per minute to cm per second
        boolean good = diameter >= THIN && diameter <= THICK;
        double share = volume / melt;
        for (Dopant dopant : Dopant.values()) {
            int i = dopant.ordinal();
            double frozen = Math.min(solute[i], ZoneRefining.effective(dopant.segregation(material), cm, FILM) * solute[i] * share);
            solute[i] -= frozen;
            (good ? setting : cropped)[i] += frozen;
        }
        melt -= volume;
        if (good) {
            fraction += volume;
            if (fraction >= 1) {
                double[] cell = new double[setting.length];
                for (int i = 0; i < cell.length; i++) cell[i] = setting[i] / fraction;
                grown.add(Trace.of(cell));
                fraction -= 1;
                for (int i = 0; i < cell.length; i++) setting[i] = cell[i] * fraction;
            }
        } else {
            wasted += volume;
        }
        if (melt <= HEEL + 1e-6) state = State.DONE;
    }

    /** 拉出来的晶体；一段都没有返回 null。 */
    public Crystal crystal() {
        return grown.isEmpty() ? null : new Crystal(material, grown, single, dislocations, false);
    }

    /** 锅底、切下来的头尾：多晶的回炉料，杂质最多。至少一段，否则返回 null。 */
    public Crystal scrap() {
        int cells = (int) Math.round(melt + wasted + fraction);
        if (cells <= 0) return null;
        double[] mean = new double[solute.length];
        for (int i = 0; i < mean.length; i++) mean[i] = (solute[i] + cropped[i] + setting[i]) / cells;
        return Crystal.even(material, Trace.of(mean), cells);
    }

    // —— 存档：一串数 ——

    /** 全部状态排成一串数，{@link #restore} 照样读回来。 */
    double[] snapshot() {
        List<Double> out = new ArrayList<>(List.of((double) material.ordinal(), charged, melt, offset, diameter, neck, fraction, single ? 1.0 : 0.0,
                dislocations, wasted, seconds, (double) state.ordinal(), (double) grown.size()));
        for (double[] part : new double[][] {solute, setting, cropped}) for (double value : part) out.add(value);
        for (Trace trace : grown) for (double value : trace.amounts()) out.add(value);
        return out.stream().mapToDouble(Double::doubleValue).toArray();
    }

    static CrystalPull restore(double[] saved) {
        int kinds = Dopant.values().length;
        int head = 13;
        CrystalPull pull = new CrystalPull(Semiconductor.values()[(int) saved[0]], saved[1], java.util.Arrays.copyOfRange(saved, head, head + kinds),
                saved[7] > 0, saved[8], saved[3]);
        pull.melt = saved[2];
        pull.diameter = saved[4];
        pull.neck = saved[5];
        pull.fraction = saved[6];
        pull.wasted = saved[9];
        pull.seconds = saved[10];
        pull.state = State.values()[(int) saved[11]];
        pull.setting = java.util.Arrays.copyOfRange(saved, head + kinds, head + 2 * kinds);
        pull.cropped = java.util.Arrays.copyOfRange(saved, head + 2 * kinds, head + 3 * kinds);
        for (int i = 0; i < (int) saved[12]; i++) {
            int from = head + (3 + i) * kinds;
            pull.grown.add(Trace.of(java.util.Arrays.copyOfRange(saved, from, from + kinds)));
        }
        return pull;
    }
}
