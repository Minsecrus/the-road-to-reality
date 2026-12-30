package com.trtr.process;

/**
 * 慢性负荷（docs/013 铅中毒、汞；016 危险物「铅、汞蒸气」）：接触毒烟累积，到阈值出症状，离开来源后缓慢消退。不致死。纯 Java。
 */
public final class ChronicLoad {
    public enum Kind {
        /** 铅：挖掘和移动变慢。 */
        LEAD(60, 0.1),
        /** 汞：手抖。 */
        MERCURY(40, 0.05),
        /** 砷：留给别的模块用，症状是虚弱。 */
        ARSENIC(40, 0.1);

        private final double threshold;
        private final double decayPerSecond;

        Kind(double threshold, double decayPerSecond) {
            this.threshold = threshold;
            this.decayPerSecond = decayPerSecond;
        }

        public double threshold() {
            return threshold;
        }

        public double decayPerSecond() {
            return decayPerSecond;
        }

        /** 负荷的上限：阈值的两倍，所以最多拖 threshold ÷ decay 秒才退到阈值以下。 */
        public double max() {
            return threshold * 2;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 没有烟囱时毒烟伤人的距离（格）。 */
    public static final int FUME_RADIUS = 3;
    /** 站在冒铅烟的设备旁每秒增加的铅负荷。 */
    public static final double LEAD_FUME_PER_SECOND = 1;
    /** 每 mol 跑掉的汞蒸气给旁边的人增加的汞负荷。 */
    public static final double MERCURY_PER_MOL = 40;

    /** 吃一条、喝一瓶带汞的，每档加多少汞负荷：满档的鱼两条就手抖，头一档的要五条。 */
    public static final double MERCURY_PER_TAINT = 8;

    public static double add(Kind kind, double load, double amount) {
        return Math.max(0, Math.min(kind.max(), load + amount));
    }

    /** 一秒的消退。 */
    public static double decay(Kind kind, double load) {
        return Math.max(0, load - kind.decayPerSecond());
    }

    public static boolean symptomatic(Kind kind, double load) {
        return load >= kind.threshold();
    }

    private ChronicLoad() {}
}
