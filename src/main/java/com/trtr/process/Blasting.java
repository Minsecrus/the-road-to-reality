package com.trtr.process;

/**
 * 爆破（docs/019 一）。炮眼里的药向岩体做功，按距离平方衰减；
 * 摊在表面（或没塞炮泥）的药只有五分之一。
 */
public final class Blasting {
    public static final double STRENGTH_PER_CHARGE = 120.0;
    public static final double SURFACE_FACTOR = 0.2;
    public static final int MAX_CHARGE = 4;
    public static final int MAX_FUSE = 8;
    /** 每格引线烧一秒。 */
    public static final int FUSE_TICKS = 20;
    public static final double MISFIRE_CHANCE = 0.10;
    /** 哑炮要等 30 秒才安全。 */
    public static final int DUD_TICKS = 600;
    /** 作用范围的硬上限（格），防止一炮扫描过大的体积。 */
    public static final int MAX_RADIUS = 6;
    /** 低于这个强度的作用忽略不计。 */
    public static final double MIN_STRENGTH = 2.0;

    /** 距药包 distance 格处的作用强度。 */
    public static double strength(int charge, double distance, boolean confined) {
        if (charge <= 0) return 0;
        double base = charge * STRENGTH_PER_CHARGE / (1.0 + distance * distance);
        return confined ? base : base * SURFACE_FACTOR;
    }

    /** 强度还不低于 MIN_STRENGTH 的最远距离，不超过 MAX_RADIUS。 */
    public static double reach(int charge, boolean confined) {
        double top = strength(charge, 0, confined);
        if (top < MIN_STRENGTH) return 0;
        return Math.min(MAX_RADIUS, Math.sqrt(top / MIN_STRENGTH - 1.0));
    }

    /** 给定硬度的岩石，一炮直接炸碎的最远距离。 */
    public static double breakRadius(int charge, boolean confined, double hardness) {
        double top = strength(charge, 0, confined);
        double needed = RockDamage.resistance(hardness);
        return top < needed ? -1 : Math.sqrt(top / needed - 1.0);
    }

    public static boolean misfires(double roll) {
        return roll < MISFIRE_CHANCE;
    }

    /** 哑炮在 30 秒内被再次摆弄会当场炸。 */
    public static boolean dudIsLive(long now, long misfiredAt) {
        return now - misfiredAt < DUD_TICKS;
    }

    public static int fuseTicks(int fuse) {
        return Math.max(1, fuse) * FUSE_TICKS;
    }

    private Blasting() {}
}
