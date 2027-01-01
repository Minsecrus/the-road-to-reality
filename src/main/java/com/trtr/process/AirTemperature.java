package com.trtr.process;

/**
 * 自然气温（docs/054）：原版群系的气候参数 → 开尔文，再算昼夜、云雨、海拔。纯 Java，世界里的读数由 fluid.NaturalAir 取。
 *
 * <p>平均气温和日较差都按 1991～2020 年气候平均值（各地气象台站）标定，每个参数值取一处植被相当的地方：
 * <pre>
 * 群系（temperature / downfall）  对应的台站      年均温 ℃   日较差 K
 * 雪林 −0.5 / 0.4               上扬斯克         −13.7      11.5
 * 雪原  0.0 / 0.5               丘吉尔港          −6.0       8.3
 * 针叶林 0.25 / 0.8             阿尔汉格尔斯克     1.9       8.0
 * 平原  0.8 / 0.4               俄克拉何马城      15.6      12.6
 * 丛林  0.95 / 0.9              马瑙斯            27.4       8.3
 * 沙漠  2.0 / 0.0               利雅得            26.2      15.2
 * </pre>
 * 平原晴天正午由此得 293 K，就是配方和旧存档一直用的 {@link com.trtr.chem.Heat#AMBIENT_K}。
 */
public final class AirTemperature {
    private static final double[] CLIMATE = {-0.5, 0.0, 0.25, 0.8, 0.95, 2.0};
    private static final double[] MEAN_K = {259.5, 267.2, 275.1, 288.8, 300.6, 299.4};
    /** 日较差随干湿变：上表六处的最小二乘直线。越干，白天晒得越热，夜里散得越快。 */
    private static final double DRY_SWING_K = 14.8;
    private static final double SWING_PER_DOWNFALL_K = 8.3;
    /**
     * 每升高一格降多少 K，从 y = 80 起算，和原版判断下雪的起点相同。原版每格降 0.00125 个群系单位，
     * 在落雪线附近（参数 0～0.25）按上表换算就是 0.04 K，所以气温和雪线对得上。
     * 真实的直减率是每米 0.0065 K：原版的山在竖直方向压扁到约六分之一，直减率跟着放大。
     */
    public static final double LAPSE_K_PER_BLOCK = 0.04;
    public static final int LAPSE_FROM_Y = 80;
    /** 下雨时厚云把日较差压掉一半（Dai、Trenberth、Karl 1999：云、湿土和降水合计压低 25%～50%）。 */
    public static final double OVERCAST_DAMPING = 0.5;
    /** 雨点、雪花落到身上时是湿球温度。相对湿度 80% 时，291 K 的雨比空气低 2 K，268 K 的雪低不到 1 K。 */
    public static final double RAIN_CHILL_K = 2;
    public static final double SNOW_CHILL_K = 0.7;

    private static final int DAY = 24000;
    /** 一天里最热在 14 点；第 0 刻是清晨 6 点。 */
    private static final int HOTTEST = 8000;

    /** 群系的年均气温，不含海拔。biomeTemperature 是群系自带的参数，不能用原版随高度修正过的那个。 */
    public static double meanK(double biomeTemperature) {
        int i = 1;
        while (i < CLIMATE.length - 1 && biomeTemperature > CLIMATE[i]) i++;
        double slope = (MEAN_K[i] - MEAN_K[i - 1]) / (CLIMATE[i] - CLIMATE[i - 1]);
        // Colder than the table (mountain tops, mods) goes on along the first stretch; hotter than it stays at the desert.
        return MEAN_K[i] + (Math.min(biomeTemperature, CLIMATE[CLIMATE.length - 1]) - CLIMATE[i]) * slope;
    }

    public static double meanK(double biomeTemperature, int y) {
        return meanK(biomeTemperature) - LAPSE_K_PER_BLOCK * Math.max(0, y - LAPSE_FROM_Y);
    }

    /** 晴天的日较差：最热减最冷。 */
    public static double swingK(double downfall) {
        return DRY_SWING_K - SWING_PER_DOWNFALL_K * Math.max(0, Math.min(1, downfall));
    }

    /**
     * 一天里的位置，−1（最冷）～1（最热）。清晨 6 点最冷，14 点最热，两段各是半条余弦
     * （de Wit 等 1978 的日温曲线，作物和土壤模型通用）。
     */
    public static double phase(long dayTime) {
        double t = Math.floorMod(dayTime, DAY);
        return t <= HOTTEST ? -Math.cos(Math.PI * t / HOTTEST) : Math.cos(Math.PI * (t - HOTTEST) / (DAY - HOTTEST));
    }

    /**
     * 此刻的气温。openness：这一处和外面的空气通到什么程度，露天 1，封死的屋里和深处的矿道 0。
     * 岩土里日变化每深 0.1～0.2 m 就减到 1/e，一格厚的墙或顶板已经隔掉全部昼夜温差。
     * overcast：雨势 0～1。
     */
    public static double airK(double meanK, double swingK, double openness, long dayTime, double overcast) {
        return meanK + swingK / 2 * openness * (1 - OVERCAST_DAMPING * overcast) * phase(dayTime);
    }

    /** 季节的冷暖透到地下 depth 格还剩几成。一年的波比一天的透得深 √365 倍，约三米减到 1/e，所以深井冬暖夏凉。 */
    public static double seasonReaching(int depth) {
        return Math.exp(-Math.max(0, depth) / 3.0);
    }

    private AirTemperature() {}
}
