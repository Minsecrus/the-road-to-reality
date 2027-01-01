package com.trtr.chem;

/**
 * 火色分档，和小件东西在空气里、在火上冷热的快慢（docs/012）。炉子自己的冷热按焦耳算，见 {@code process.FurnaceModel}；
 * 燃料见 {@code process.FurnaceFuel}。
 */
public final class Heat {
    /**
     * 标称常温：物料入库时记它，意思是"和周围一样"；规则和试算不给环境温度时也按它。
     * 要问世界里某处此刻几度，用 {@code fluid.Atmosphere.ambientK}。
     */
    public static final double AMBIENT_K = 293;
    public static final double HEATING_RATE = 0.06;
    public static final double COOLING_RATE = 0.03;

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

    private Heat() {}
}
