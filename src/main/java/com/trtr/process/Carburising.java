package com.trtr.process;

/**
 * 渗碳（docs/013 M3c）：1200 K 以上保温，渗层深度随时间的平方根增长；
 * 表面含碳按表中三点（2、5、10 分钟 → 0.5、0.9、1.2%）在 √t 上分段线性。
 */
public final class Carburising {
    public static final double SOAK_K = 1200;
    /** 渗透整个截面所需的保温时间。 */
    public static final double THROUGH_SECONDS = 600;
    /** 骨粉催渗：时间减 30%。 */
    public static final double CATALYST_TIME_FACTOR = 0.7;
    /** 表面超过此含碳量成生铁，开裂。 */
    public static final double CRACK_CARBON = 1.7;
    /** 表里含碳差小于此值算均匀。 */
    public static final double UNIFORM_TOLERANCE = 0.1;

    /** 泡钢未均匀化时韧性打的折扣。 */
    public static final double BLISTER_TOUGHNESS = 0.6;

    /** 泥封在这个窑温以上开裂：陶窑（至多 1420 K）烧不坏，鼓风的砖砌大窑会。 */
    public static final double SEAL_FAIL_K = 1450;
    /** 漏气的盒子里每保温一轮（30 秒），工件有这么多烧成氧化皮。 */
    public static final double SCALE_LOSS_PER_ROUND = 0.02;
    public static final int ROUND_SECONDS = 30;

    public static boolean sealHolds(double temperatureK) {
        return temperatureK <= SEAL_FAIL_K;
    }

    /** 盒子漏气：炭烧光，渗碳停在漏气那一刻；之后表面脱碳，退回原含碳量以下。 */
    public static Profile leaked(Profile atLeak, double baseCarbon, int leakedSeconds) {
        if (leakedSeconds <= 0) {
            return atLeak;
        }
        double rounds = leakedSeconds / (double) ROUND_SECONDS;
        double surface = Math.max(0, Math.min(atLeak.surface(), baseCarbon) - 0.01 * rounds);
        return new Profile(surface, atLeak.core(), false);
    }

    /** 漏气的盒子里工件剩下的金属份额（其余成了氧化皮）。 */
    public static double metalLeft(int leakedSeconds) {
        return Math.max(0.5, 1 - SCALE_LOSS_PER_ROUND * Math.max(0, leakedSeconds) / ROUND_SECONDS);
    }

    private static final double[] TABLE_SECONDS = {120, 300, 600};
    private static final double[] TABLE_SURFACE = {0.5, 0.9, 1.2};

    public enum Depth {
        NONE, SHALLOW, MEDIUM, THROUGH;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 含碳分布：表面、芯部（质量%）；blister 表示渗透后未经折叠均匀化的泡钢。 */
    public record Profile(double surface, double core, boolean blister) {
        public Profile {
            surface = Math.round(Math.max(0, surface) * 100.0) / 100.0;
            core = Math.round(Math.max(0, core) * 100.0) / 100.0;
        }

        public static Profile uniform(double carbonPercent) {
            return new Profile(carbonPercent, carbonPercent, false);
        }

        public double mean() {
            return (surface + core) / 2.0;
        }

        public boolean uniform() {
            return Math.abs(surface - core) < UNIFORM_TOLERANCE;
        }

        /** 折叠锻打一次：表里各向平均值靠近一半；差值小于 0.1 即视为均匀。 */
        public Profile folded() {
            double mean = mean();
            Profile next = new Profile((surface + mean) / 2.0, (core + mean) / 2.0, blister);
            return next.uniform() ? uniform(mean) : next;
        }

        public boolean cracked() {
            return surface > CRACK_CARBON;
        }
    }

    /** 有效保温时间：骨粉把所需时间减 30%。 */
    public static double effectiveSeconds(double seconds, boolean catalyst) {
        return catalyst ? seconds / CATALYST_TIME_FACTOR : seconds;
    }

    /** 渗层深度占半厚的比例：√(t ÷ 600 秒)，到 1 为渗透。 */
    public static double depthFraction(double effectiveSeconds) {
        return Math.min(1.0, Math.sqrt(Math.max(0, effectiveSeconds) / THROUGH_SECONDS));
    }

    public static Depth depth(double effectiveSeconds) {
        double fraction = depthFraction(effectiveSeconds);
        if (fraction <= 0) return Depth.NONE;
        if (fraction >= 1) return Depth.THROUGH;
        return fraction < 0.6 ? Depth.SHALLOW : Depth.MEDIUM;
    }

    /** 表面含碳：在 √t 上过 (0, 原含碳)、(2 分, 0.5)、(5 分, 0.9)、(10 分, 1.2)，之后沿最后一段斜率继续。 */
    public static double surfaceCarbon(double effectiveSeconds, double baseCarbon) {
        double x = Math.sqrt(Math.max(0, effectiveSeconds));
        double previousX = 0;
        double previousY = Math.min(baseCarbon, TABLE_SURFACE[0]);
        double slope = 0;
        for (int i = 0; i < TABLE_SECONDS.length; i++) {
            double nextX = Math.sqrt(TABLE_SECONDS[i]);
            slope = (TABLE_SURFACE[i] - previousY) / (nextX - previousX);
            if (x <= nextX) {
                return Math.max(baseCarbon, previousY + slope * (x - previousX));
            }
            previousX = nextX;
            previousY = TABLE_SURFACE[i];
        }
        return Math.max(baseCarbon, previousY + slope * (x - previousX));
    }

    /** 芯部含碳：原含碳 + (表面 − 原含碳) × 0.5 × 深度²。渗透后仍只有表面增量的一半，所以泡钢要折叠。 */
    public static double coreCarbon(double effectiveSeconds, double baseCarbon) {
        double depth = depthFraction(effectiveSeconds);
        return baseCarbon + (surfaceCarbon(effectiveSeconds, baseCarbon) - baseCarbon) * 0.5 * depth * depth;
    }

    /** 一件含碳均匀的铁保温若干秒后的含碳分布。 */
    public static Profile carburise(double baseCarbon, double seconds, boolean catalyst) {
        double effective = effectiveSeconds(seconds, catalyst);
        return new Profile(surfaceCarbon(effective, baseCarbon), coreCarbon(effective, baseCarbon),
                depth(effective) == Depth.THROUGH);
    }

    private Carburising() {}
}
