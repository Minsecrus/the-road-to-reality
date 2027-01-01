package com.trtr.process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 一带的地下水被抽低了多少（docs/058 地下水）。纯数值，不依赖 Minecraft。
 *
 * <p>按区块分格，每格只记水位比天然的低几米。抽水让自己那一格降下去，四周的水往这里渗（Darcy 定律的有限差分），
 * 于是井的四周出现一个越往外越浅的降落漏斗；停了抽，当地下渗的雨水和邻格的水慢慢把它填平。
 * 河和海的水位不动：漏斗伸到河边，补进来的就是河水，由 {@link Captured} 报给水账去扣。
 *
 * <p>没人抽的地方不在账上，所以只有真的有漏斗的地方才花时间算。
 */
public final class Aquifer {
    /**
     * 地底下是什么。transmissivity：相邻两格水位差一米，每秒渗过去多少 mB；storage：水位降一米，一格里流出来多少 mB。
     *
     * <p>谷地里几十米厚的冲积土：导水系数 3×10⁻⁴ m²/s，给水度 0.1；山坡上裂隙不多的岩石：5×10⁻⁵ m²/s，0.02
     * （Freeze、Cherry《Groundwater》表 2.2、2.4 的中间值）。一格 256 平方米，时间换算见 {@link WaterScale}。
     */
    public enum Ground {
        FILL(3e-4, 0.1), ROCK(5e-5, 0.02);

        public final double transmissivity;
        public final double storage;

        Ground(double squareMetresPerSecond, double yield) {
            transmissivity = WaterScale.mbPerSecond(squareMetresPerSecond);
            storage = yield * Drainage.CELL * Drainage.CELL * WaterScale.BLOCK_MB;
        }
    }

    /** 地的样子。cell 是区块坐标的编号，{@link #beside} 给相邻的四格。 */
    public interface Land {
        Ground ground(long cell);

        /** 河、海所在的格子：水位不降。 */
        boolean open(long cell);

        /** 这一格此刻每秒有多少雨水往地下走，mB。 */
        double recharge(long cell);

        long beside(long cell, int side);
    }

    /** cell 的河水或者当地的径流，每秒有 milliBuckets 补进了漏斗。 */
    @FunctionalInterface
    public interface Captured {
        void from(long cell, double milliBuckets);
    }

    /** 雨水把漏斗填平的时间尺度：现实里一个湿季，这里两天。漏斗也就铺开两三格（区块）远。 */
    public static final double RECOVERY_SECONDS = 2400;
    /** 差这么几米就算平了，往外也不再铺开，米。 */
    private static final double FLAT = 0.01;
    private static final int SIDES = 4;

    private static final class Cell {
        double lower;
        /** 河边、海边的格子被直接抽走的，等着记到河账上，mB。 */
        double taken;
        double change;
        Ground ground;
        boolean open;
    }

    private final Land land;
    private final Map<Long, Cell> cells = new HashMap<>();

    public Aquifer(Land land) {
        this.land = land;
    }

    private Cell cell(long key) {
        return cells.computeIfAbsent(key, unused -> {
            Cell cell = new Cell();
            cell.ground = land.ground(key);
            cell.open = land.open(key);
            return cell;
        });
    }

    /** 水位比天然的低几米。 */
    public double lowered(long cell) {
        Cell known = cells.get(cell);
        return known == null ? 0 : Math.max(0, known.lower);
    }

    /** 从这一格的地里抽走 milliBuckets；负数是渗回去。 */
    public void take(long cell, double milliBuckets) {
        if (milliBuckets == 0) return;
        Cell here = cell(cell);
        if (here.open) here.taken += milliBuckets; else here.lower += milliBuckets / here.ground.storage;
    }

    public boolean isEmpty() {
        return cells.isEmpty();
    }

    /** 过 seconds 秒（一两分钟以内）：往外铺开、往里渗、雨水补。 */
    public void step(double seconds, Captured captured) {
        List<Long> keys = new ArrayList<>(cells.keySet());
        for (long key : keys) {
            Cell here = cells.get(key);
            if (here.lower <= FLAT || here.open) continue;
            for (int side = 0; side < SIDES; side++) cell(land.beside(key, side));
        }
        for (Map.Entry<Long, Cell> entry : cells.entrySet()) {
            Cell here = entry.getValue();
            if (here.open) continue;
            double in = 0;
            for (int side = 0; side < SIDES; side++) {
                long next = land.beside(entry.getKey(), side);
                Cell beside = cells.get(next);
                if (beside == null) continue;
                // Water runs towards the lower table; two kinds of ground in a row pass what the tighter lets through.
                double way = 2 / (1 / here.ground.transmissivity + 1 / beside.ground.transmissivity);
                double flow = way * (here.lower - beside.lower);
                in += flow;
                if (beside.open && flow > 0) beside.taken += flow * seconds;
            }
            double rain = Math.min(land.recharge(entry.getKey()), Math.max(0, here.lower) * here.ground.storage / RECOVERY_SECONDS);
            if (rain > 0) captured.from(entry.getKey(), rain);
            here.change = (in + rain) * seconds / here.ground.storage;
        }
        for (Map.Entry<Long, Cell> entry : cells.entrySet()) {
            Cell here = entry.getValue();
            here.lower = Math.max(0, here.lower - here.change);
            here.change = 0;
            if (here.taken != 0) captured.from(entry.getKey(), here.taken / seconds);
            here.taken = 0;
        }
        cells.entrySet().removeIf(entry -> entry.getValue().lower < FLAT / 10 && !nearCone(entry.getKey()));
    }

    private boolean nearCone(long cell) {
        for (int side = 0; side < SIDES; side++) {
            if (lowered(land.beside(cell, side)) > FLAT) return true;
        }
        return false;
    }

    // ---- 一口井

    /**
     * 把一口井每秒每米水位差能来多少水。conductance 是井壁本身透过来的；井小，水得从四面挤到一处，
     * 离井越近降得越陡，再打一道折扣（Thiem 公式，格子的等效半径取 0.2 格宽，Peaceman 1978）。columns 是井的水面有几格。
     */
    public static double wellYield(double conductance, int columns, Ground ground) {
        if (conductance <= 0) return 0;
        double radius = Math.sqrt(Math.max(1, columns) / Math.PI);
        double crowding = Math.max(0, Math.log(0.2 * Drainage.CELL / radius)) / (2 * Math.PI * ground.transmissivity);
        return 1 / (1 / conductance + crowding);
    }

    /** 水面有 columns 格的井，从 low 涨回 high 要几秒。来水随水位差变小，所以越往上越慢；到不了 table 以上。 */
    public static double refillSeconds(double yield, int columns, double low, double high, double table) {
        if (high <= low) return 0;
        if (yield <= 0 || high >= table) return Double.POSITIVE_INFINITY;
        return columns * WaterScale.BLOCK_MB / yield * Math.log((table - low) / (table - high));
    }

    // ---- 存盘

    public Map<Long, Double> saved() {
        Map<Long, Double> saved = new HashMap<>();
        cells.forEach((key, cell) -> {
            if (cell.lower > 0) saved.put(key, cell.lower);
        });
        return saved;
    }

    public void restore(long cell, double lower) {
        Cell here = cell(cell);
        if (!here.open) here.lower = lower;
    }
}
