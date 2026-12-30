package com.trtr.process;

/**
 * 顶板（docs/019 二）。一片无支撑顶板的最短边超过岩石的自稳跨度后，每个游戏分钟有概率塌落。
 */
public final class RoofStability {
    /** 019 顶板表。 */
    public enum RockClass {
        /** 花岗岩、玄武岩、石英岩。 */
        HARD(7, 0.02),
        /** 石头、安山岩、石灰岩。 */
        MEDIUM(5, 0.04),
        /** 砂岩、板岩。 */
        LAYERED(4, 0.06),
        /** 页岩、煤、风化岩。 */
        WEAK(2, 0.12),
        /** 土、砂、砾：交给原版重力。 */
        LOOSE(1, 1.0);

        private final int span;
        private final double chance;

        RockClass(int span, double chance) {
            this.span = span;
            this.chance = chance;
        }

        public int span() {
            return span;
        }

        public double collapseChancePerMinute() {
            return chance;
        }
    }

    /** 判定只看挖掘点周围这么多格。 */
    public static final int SCAN_RADIUS = 8;
    /** 一个游戏分钟。 */
    public static final int ROLL_TICKS = 1200;
    /** 塌落前的预兆持续 10 秒。 */
    public static final int WARNING_TICKS = 200;

    /** 支护的支撑范围（格）。 */
    public static final int TIMBER_SET_SPAN = 3;
    public static final int MASONRY_ARCH_SPAN = 5;
    /** 铁、钢支架：跨 5 格（019 支护表）。 */
    public static final int STEEL_SUPPORT_SPAN = 5;
    /** 轧机轧的大梁（017 结构材料）：熟铁 8 格，钢 10 格；再宽就要钢筋混凝土（12 格）。 */
    public static final int IRON_GIRDER_SPAN = 8;
    public static final int STEEL_GIRDER_SPAN = 10;

    // —— 木支护腐朽（019：潮湿巷道里每 20 个游戏日有 5% 概率失效，涂煤焦油后不腐） ——
    public static final double ROT_CHANCE = 0.05;
    public static final int ROT_PERIOD_TICKS = 20 * 24000;

    /** 折成每次随机刻的失效概率：一个方块平均每 4096 ÷ randomTickSpeed 刻轮到一次。 */
    public static double rotChancePerRandomTick(int randomTickSpeed) {
        if (randomTickSpeed <= 0) return 0;
        double ticksInPeriod = ROT_PERIOD_TICKS * randomTickSpeed / 4096.0;
        return 1 - Math.pow(1 - ROT_CHANCE, 1 / ticksInPeriod);
    }

    // —— 碎石堆的堆角（007）：相邻两堆最多差 6 层（约 37°），再陡就往低处滑一层 ——
    public static final int RUBBLE_REPOSE_LAYERS = 6;

    public static boolean rubbleSlumps(int layers, int neighbourLayers) {
        return layers - neighbourLayers > RUBBLE_REPOSE_LAYERS;
    }

    /** 两个方向上连续无支撑顶板的长度，取短边。 */
    public static int shortSide(int runX, int runZ) {
        return Math.min(runX, runZ);
    }

    public static boolean exceeds(RockClass rock, int runX, int runZ) {
        return shortSide(runX, runZ) > rock.span();
    }

    /** 超跨后这一分钟是否塌落；roll 是 [0,1) 的随机数。 */
    public static boolean collapses(RockClass rock, int runX, int runZ, double roll) {
        return exceeds(rock, runX, runZ) && roll < rock.collapseChancePerMinute();
    }

    /** 超跨状态下撑过 minutes 分钟的概率。 */
    public static double survival(RockClass rock, int minutes) {
        return Math.pow(1.0 - rock.collapseChancePerMinute(), minutes);
    }

    /**
     * 在一张"无支撑顶板"平面图上量 (x, z) 处的连续长度。axisX 为真沿 x 量。
     * 图外视为有支撑。
     */
    public static int run(boolean[][] unsupported, int x, int z, boolean axisX) {
        if (!at(unsupported, x, z)) return 0;
        int length = 1;
        for (int step = 1; at(unsupported, axisX ? x + step : x, axisX ? z : z + step); step++) length++;
        for (int step = 1; at(unsupported, axisX ? x - step : x, axisX ? z : z - step); step++) length++;
        return length;
    }

    public static boolean unstable(RockClass rock, boolean[][] unsupported, int x, int z) {
        return at(unsupported, x, z) && exceeds(rock, run(unsupported, x, z, true), run(unsupported, x, z, false));
    }

    private static boolean at(boolean[][] grid, int x, int z) {
        return x >= 0 && x < grid.length && z >= 0 && z < grid[x].length && grid[x][z];
    }

    private RoofStability() {}
}
