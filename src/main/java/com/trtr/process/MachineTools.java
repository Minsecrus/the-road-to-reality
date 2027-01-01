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

    /**
     * 切完以后零件占毛坯的重量，其余成切屑，一克不少。车轴只光一刀外圆，丝杠要车出牙槽，轴套从实心锭里车成一圈，
     * 铸好孔的气缸和机架只刮掉表皮，炮管从实心铸件里镗出膛来，齿槽占去齿坯的一小半圆周，轴承是一段轴切开磨出来的。
     */
    public static final double SHAFT_KEPT = 0.85, SCREW_KEPT = 0.7, BUSHING_KEPT = 0.5, CYLINDER_KEPT = 0.9, FRAME_KEPT = 0.93,
            BARREL_KEPT = 0.75, GEAR_KEPT = 0.8, BEARING_KEPT = 0.6, VALVE_KEPT = 0.7, EDGE_KEPT = 0.97;
    /** 车一件轴套夹上这么多 mol 的铜料，大块的先锯下这一截。 */
    public static final double BUSHING_MOL = 10;

    /** 做轴套的料：铜、青铜、黄铜。铜要占六成以上；脆得一夹就裂的不行。 */
    public static boolean bushingStock(com.trtr.chem.Mixture metal) {
        return metal.totalMoles() >= BUSHING_MOL - 1e-6 && metal.weightPercent(com.trtr.chem.Element.CU) >= 60
                && com.trtr.chem.CopperAlloy.toughness(metal) >= 0.5;
    }

    /**
     * 丝杠和螺母：牙面上受着 2 MPa，车一刀慢慢走，每秒两厘米。牙磨去十丝，车出来的螺距就差一档。
     */
    public static final double SCREW_PASCALS = 2e6, SCREW_SPEED = 0.02, SCREW_LIMIT = 1e-4;
    /** 丝杠磨过一半，当低一档的用。 */
    public static final double SCREW_SPOILT = 0.5;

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
