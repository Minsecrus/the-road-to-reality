package com.trtr.process;

/**
 * 机床（docs/014 机床）。精度是 M4 的隐藏资源：零件带精度档位，设备有所需精度。
 *
 * <pre>
 * 机床        动力     精度
 * 脚踏车床    人力     1
 * 镗床        600 W    2
 * 丝杠车床    500 W    装着的丝杠的精度 + 1，至多 3（用自己车出的丝杠换上去，精度逐代提高）
 * 刨床、铣床  800 W    3
 * 磨床        500 W    4
 * </pre>
 */
public final class MachineTools {
    /** 每件的加工时间，秒。 */
    public static final double SECONDS = 8;
    /** 脚踏车床踩一下顶多少秒。 */
    public static final int TREADLE_HOLD_SECONDS = 2;
    public static final int MAX_PRECISION = 4;

    public enum Tool {
        TREADLE_LATHE(0, 1), BORING_MILL(600, 2), SCREW_LATHE(500, 3), PLANER(800, 3), GRINDER(500, 4);

        private final double watts;
        private final int precision;

        Tool(double watts, int precision) {
            this.watts = watts;
            this.precision = precision;
        }

        public double watts() {
            return watts;
        }

        /** 这种机床能达到的最高精度。 */
        public int precision() {
            return precision;
        }

        public boolean humanPowered() {
            return watts <= 0;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 设备所需的精度（docs/014）。 */
    public static final int WATT_ENGINE_PRECISION = 2;
    public static final int HIGH_PRESSURE_PRECISION = 3;
    public static final int TURBINE_PRECISION = 4;

    /** 丝杠车床的出品精度：装着的丝杠精度 + 1，至多 3；没装丝杠不能干活（0）。 */
    public static int screwLathePrecision(int installedScrewPrecision) {
        return installedScrewPrecision <= 0 ? 0 : Math.min(Tool.SCREW_LATHE.precision(), installedScrewPrecision + 1);
    }

    private MachineTools() {}
}
