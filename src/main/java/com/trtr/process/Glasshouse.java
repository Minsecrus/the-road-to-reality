package com.trtr.process;

/**
 * 玻璃房的热平衡（docs/020 温室）。纯规则：太阳进来多少、余热送来多少、围护和天窗漏掉多少，两边一平就是屋里比外头热几度。
 *
 * <p>不记蓄热：一间玻璃房的空气和表土几个小时就跟上，一天当现实的一天，所以哪个时刻问，就按那个时刻的太阳算。
 */
public final class Glasshouse {
    /** 单层玻璃的传热系数 W/(m²·K)，两层夹一层空气减半（建筑热工手册的通用值 5.8 和 2.9）。 */
    public static final double U_GLASS = 5.8, U_DOUBLE = 2.9;
    /**
     * 正午水平面上的日照，W/m²。取全年阴晴平均，折成二十四小时平均约 190，和中纬度的年均日照相当。
     */
    public static final double NOON_SUN = 600;
    /** 下雨天云挡掉的日照。 */
    private static final double CLOUD = 0.7;
    /** 透进玻璃、又没有叫叶子蒸腾带走的那一份，才把屋子晒热：透过七成，其中一半变成显热（估计）。 */
    private static final double WARMS = 0.35;
    /** 门缝、搭接缝漏风：每小时换一遍气，每立方米空气 1200 J/K。 */
    private static final double LEAK_PER_CELL = 1200.0 / 3600;
    /** 开着的一扇天窗每秒换掉约 0.17 m³：半平方米、屋里热十度时热空气自己往外冒的量。 */
    public static final double VENT_W_PER_K = 200;
    /** 一段铸铁散热管，比屋里每热一度散多少，W/K（带翅片，一米多长）。 */
    public static final double PIPE_W_PER_K = 10;

    /** 叶温过了三十五度就不长，过八度全停：多数庄稼光合的高温上限在这上下。 */
    private static final double SCORCH_K = 308, SCORCH_SPAN_K = 8;
    /** 关死的玻璃房里叶子吐出来的水汽把空气逼到这么潮。 */
    private static final double CLOSED_HUMIDITY = 0.93;
    /** 潮到这个份上，灰霉就起来了：温室里防灰霉的通行说法是压在八成半以下。 */
    public static final double MOULD_FROM = 0.86;
    private static final double MOULD_TAKES = 0.35;

    /**
     * 一间玻璃房。
     *
     * @param cells     空处多少格
     * @param sunlit    见得到天的地面，m²
     * @param lossWPerK 墙、屋顶、缝一共每度漏多少
     * @param vents     开着的天窗
     */
    public record House(int cells, double sunlit, double lossWPerK, int vents) {
        public static House of(int cells, double sunlit, double single, double doubled, double plain, double insulated, int vents) {
            return new House(cells, sunlit, single * U_GLASS + doubled * U_DOUBLE + plain * Refrigeration.U_PLAIN + insulated * Refrigeration.U_INSULATED
                    + cells * LEAK_PER_CELL, vents);
        }

        private double exchange() {
            return lossWPerK + vents * VENT_W_PER_K;
        }

        /** 比外面热几度。sun 是这一刻的日照 W/m²，heating 是散热管送来的 W。 */
        public double warmerK(double sun, double heating) {
            return (sunlit * sun * WARMS + heating) / exchange();
        }

        /** 屋里的相对湿度；outside 是外面那股空气到了屋里这个温度的湿度。 */
        public double humidity(double outside) {
            return Math.max(outside, outside + (CLOSED_HUMIDITY - outside) * lossWPerK / exchange());
        }
    }

    /** 这个时刻的日照，W/m²；rain 是雨势 0～1。 */
    public static double sun(long dayTime, double rain) {
        double height = Math.sin(Math.PI * Math.floorMod(dayTime, 24000) / 12000);
        return Math.max(0, height) * NOON_SUN * (1 - CLOUD * rain);
    }

    /** 昼夜平均的日照。 */
    public static double meanSun() {
        return NOON_SUN / Math.PI;
    }

    /** 这会儿热得长不动了：剩几成。 */
    public static double heatFactor(double airK) {
        return Math.max(0, Math.min(1, 1 - (airK - SCORCH_K) / SCORCH_SPAN_K));
    }

    /** 灰霉过后剩几成。 */
    public static double mouldFactor(double humidity) {
        return 1 - MOULD_TAKES * Math.max(0, Math.min(1, (humidity - MOULD_FROM) / (CLOSED_HUMIDITY - MOULD_FROM)));
    }

    // ---- 二氧化碳

    /** 空气里本来有的二氧化碳，mol/格：一立方米约四十摩尔空气的万分之四。 */
    public static final double AIR_CO2 = 40 * 4e-4;

    /**
     * 二氧化碳给的快慢，敞着的地里是 1。关死的玻璃房里叶子把它吸掉一半，长得慢两成；烟道气、发酵罐放进来的能补到三倍浓度，
     * 长得快三成，再多没有用（C3 作物的响应曲线，温室施气肥的通行目标是 1000 ppm 上下）。
     */
    public static double carbonFactor(double closed, double extraMolPerCell) {
        double inside = AIR_CO2 * (1 - 0.5 * closed) + extraMolPerCell;
        double times = inside / AIR_CO2;
        return times < 1 ? 1 - 0.4 * (1 - times) : 1 + 0.3 * Math.min(1, (times - 1) / 1.5);
    }

    private Glasshouse() {}
}
