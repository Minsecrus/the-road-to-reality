package com.trtr.process;

/** 石器时代补全里的数值（docs/020 第一节）。 */
public final class StoneAge {
    /** 磨一把石斧要两分钟。 */
    public static final int GRIND_TICKS = 2400;
    public static final int ROUGH_AXE_DURABILITY = 80;
    /** 磨制石斧：耐久 ×3，砍树 ×1.5。 */
    public static final int GROUND_AXE_DURABILITY = ROUGH_AXE_DURABILITY * 3;
    public static final float ROUGH_AXE_SPEED = 2.0F;
    public static final float GROUND_AXE_SPEED = ROUGH_AXE_SPEED * 1.5F;

    /** 筋腱绑的工具耐久 +20%。 */
    public static int sinewDurability(int base) {
        return (int) Math.round(base * 1.2);
    }

    /** 投矛初速；射程与初速平方成正比，投矛器让距离 ×2。 */
    public static final float SPEAR_VELOCITY = 1.5F;

    public static float spearVelocity(boolean thrower) {
        return thrower ? SPEAR_VELOCITY * (float) Math.sqrt(2) : SPEAR_VELOCITY;
    }

    /** 割口后树脂渗出要的时间。 */
    public static final int RESIN_TICKS = 2400;

    /** 篝火添柴规则：每份木柴烧 5 分钟；灰烬保留火种 1 个游戏日。 */
    public static final int FUEL_TICKS = 6000;
    public static final int EMBER_TICKS = 24000;
    /** 火种罐里的炭火能保持的时间。 */
    public static final int EMBER_JAR_TICKS = 24000;

    /** 添一份柴后的熄灭时刻：在还没烧完的基础上顺延。 */
    public static long refuel(long burnsOutAt, long now) {
        return Math.max(burnsOutAt, now) + FUEL_TICKS;
    }

    public static boolean burnedOut(long burnsOutAt, long now) {
        return now >= burnsOutAt;
    }

    /** 灰烬里还有没有火种。 */
    public static boolean embersAlive(long wentOutAt, long now) {
        return now - wentOutAt < EMBER_TICKS;
    }

    /** 热石离火后能用多久。 */
    public static final int HOT_STONE_TICKS = 1200;

    private StoneAge() {}
}
