package com.trtr.chem;

/**
 * 炉窑热模型（docs/012）：每步温度向目标温度弛豫。
 * 目标 = 燃料火温 + 烟囱抽风 + 鼓风增量；熄火时为环境温度。
 */
public final class Heat {
    public static final double AMBIENT_K = 293;
    public static final double HEATING_RATE = 0.06;
    public static final double COOLING_RATE = 0.03;
    public static final double CHIMNEY_BONUS_K = 40;
    public static final int MAX_CHIMNEY = 3;

    public enum Fuel {
        FIREWOOD(40, 1150, 100),
        CHARCOAL(90, 1300, 250);

        private final int burnSeconds;
        private final double flameK;
        private final double blastBonusK;

        Fuel(int burnSeconds, double flameK, double blastBonusK) {
            this.burnSeconds = burnSeconds;
            this.flameK = flameK;
            this.blastBonusK = blastBonusK;
        }

        public int burnSeconds() {
            return burnSeconds;
        }

        public double flameK() {
            return flameK;
        }

        public double blastBonusK() {
            return blastBonusK;
        }
    }

    /** 黑体火色分档：没有温度计时玩家只看到这个。 */
    public enum FireColor {
        NONE(0), DARK_RED(800), CHERRY(1000), ORANGE_RED(1150), ORANGE_YELLOW(1300), YELLOW_WHITE(1450);

        private final double fromK;

        FireColor(double fromK) {
            this.fromK = fromK;
        }

        public static FireColor of(double temperatureK) {
            FireColor result = NONE;
            for (FireColor color : values()) {
                if (temperatureK >= color.fromK) {
                    result = color;
                }
            }
            return result;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 一步（1 秒）后的温度。 */
    public static double step(double temperatureK, double targetK) {
        double rate = targetK > temperatureK ? HEATING_RATE : COOLING_RATE;
        return temperatureK + (targetK - temperatureK) * rate;
    }

    /** 陶窑：烟囱每节 +40 K，最多三节。fuel 为 null 表示熄火。 */
    public static double kilnTarget(Fuel fuel, int chimney) {
        return fuel == null ? AMBIENT_K : fuel.flameK() + CHIMNEY_BONUS_K * Math.max(0, Math.min(MAX_CHIMNEY, chimney));
    }

    /** 坩埚炉：鼓风时加上燃料的鼓风增量。 */
    public static double furnaceTarget(Fuel fuel, boolean blast) {
        return fuel == null ? AMBIENT_K : fuel.flameK() + (blast ? fuel.blastBonusK() : 0);
    }

    private Heat() {}
}
