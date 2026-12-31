package com.trtr.process;

/**
 * 液态空气分馏（docs/014 M4e 其他：压缩 + 节流膨胀 → 纯氧、纯氮）。纯规则。
 * 空气按 78% 氮、21% 氧、0.93% 氩计。氩从塔的中段抽，顶上有东西接才收，不然照旧放掉。
 * 规格没给速率和功率：取压缩机同级的 15 kW，满功率每秒分 2 mol 空气。
 */
public final class AirSeparation {
    public static final double WATTS = 15_000;
    public static final double AIR_MOL_PER_SECOND = 2;
    public static final double NITROGEN_FRACTION = 0.78;
    public static final double OXYGEN_FRACTION = 0.21;

    /** 这一秒分出的氮，mol。 */
    public static double nitrogen(double ratio) {
        return AIR_MOL_PER_SECOND * Math.max(0, Math.min(1, ratio)) * NITROGEN_FRACTION;
    }

    /** 这一秒分出的氧，mol。 */
    public static double oxygen(double ratio) {
        return AIR_MOL_PER_SECOND * Math.max(0, Math.min(1, ratio)) * OXYGEN_FRACTION;
    }

    public static final double ARGON_FRACTION = 0.0093;

    /** 这一秒分出的氩，mol。 */
    public static double argon(double ratio) {
        return AIR_MOL_PER_SECOND * Math.max(0, Math.min(1, ratio)) * ARGON_FRACTION;
    }

    private AirSeparation() {}
}
