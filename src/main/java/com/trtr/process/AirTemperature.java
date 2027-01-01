package com.trtr.process;

/**
 * 自然的空气（docs/054）：原版群系的气候参数 → 几度、多潮，再算昼夜、云雨、海拔。纯 Java，世界里的读数由 fluid.NaturalAir 取。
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

    /** 一年里夏天比全年平均暖、冬天比它冷这么多，K：温带大陆的中等数（热带小得多，西伯利亚大得多），是估计。 */
    private static final double YEAR_SWING_K = 12;

    /** 全年里气温高出 baseK 的部分，平均每天多少 K：农学上的积温。年均低于起始温度的地方，夏天照样长一阵。 */
    private static double degreeDays(double meanK, double baseK) {
        double over = (meanK - baseK) / YEAR_SWING_K;
        if (over >= 1) return meanK - baseK;
        return over <= -1 ? 0 : YEAR_SWING_K / Math.PI * (Math.sqrt(1 - over * over) + over * Math.acos(-over));
    }

    /**
     * 起始生长温度是 baseK 的植物在年均 meanK 的地方长得多快，平原是 1。世界里没有四季，一季就当一年，所以按全年的积温算。
     * 再暖也最多快一半：水、肥、光跟不上。
     */
    public static double growing(double meanK, double baseK) {
        return Math.min(1.5, degreeDays(meanK, baseK) / degreeDays(meanK(0.8), baseK));
    }

    /** 季节的冷暖透到地下 depth 格还剩几成。一年的波比一天的透得深 √365 倍，约三米减到 1/e，所以深井冬暖夏凉。 */
    public static double seasonReaching(int depth) {
        return Math.exp(-Math.max(0, depth) / 3.0);
    }

    // ---- 湿度

    /**
     * 年均相对湿度随群系 downfall 走，取同一批台站，数据见维基百科各城市条目的气候表（2027 年 1 月查）：
     * <pre>
     * downfall  台站              年均相对湿度   出处
     * 0         利雅得（旧机场）   26%           1991～2020，NOAA
     * 0.4       俄克拉何马城       65%           1961～1990，NOAA
     * 0.4       上扬斯克           69%           1991～2020，Погода и Климат
     * 0.8       阿尔汉格尔斯克     80%           1991～2020，Pogoda.ru.net
     * 0.9       马瑙斯             81%           1991～2020，巴西国家气象研究所（INMET）
     * 0.5       丘吉尔港           只查到 15 时的 72%（加拿大环境部），全天平均没有查到，估计 77%，不参与定线
     * </pre>
     * 0.4 取两站的平均。0.9 以上没有台站，按 0.8～0.9 的走势外推，是估计。
     */
    private static final double[] DOWNFALL = {0, 0.4, 0.8, 0.9, 1};
    private static final double[] MEAN_HUMIDITY = {0.26, 0.67, 0.80, 0.81, 0.82};
    /** 下雨下雪时露天的相对湿度；深处的矿道常年渗水，也在这一档。 */
    public static final double NEARLY_SATURATED = 0.95;

    public static double meanHumidity(double downfall) {
        double d = Math.max(0, Math.min(1, downfall));
        int i = 1;
        while (i < DOWNFALL.length - 1 && d > DOWNFALL[i]) i++;
        return MEAN_HUMIDITY[i - 1] + (MEAN_HUMIDITY[i] - MEAN_HUMIDITY[i - 1]) * (d - DOWNFALL[i - 1]) / (DOWNFALL[i] - DOWNFALL[i - 1]);
    }

    /** 水面上的饱和水汽压，Pa（Magnus 公式，Alduchov、Eskridge 1996 的系数）。 */
    public static double saturationPa(double temperatureK) {
        double celsius = temperatureK - 273.15;
        return 610.94 * Math.exp(17.625 * celsius / (celsius + 243.04));
    }

    /**
     * 空气里的水汽一天里差不多不变，变的是温度：同样这些水汽，午后热了就显得干，夜里凉了就返潮，
     * 搬进冷库更是饱和、结露。返回相对湿度 0～1。
     */
    public static double humidity(double vapourPa, double temperatureK) {
        return Math.max(0, Math.min(1, vapourPa / saturationPa(temperatureK)));
    }

    /** 平原一天里平均的饱和差，Pa：晾一件东西要多久都是照这样的天气定的。 */
    private static final double MILD_DEFICIT_PA = (1 - meanHumidity(0.4)) * saturationPa(meanK(0.8));

    /** 东西晾在这样的空气里干得多快，平原平均的天气是 1。水汽跑得多快看饱和差，所以又热又干的沙漠最快，冷和潮都慢。 */
    public static double drying(double temperatureK, double humidity) {
        return (1 - humidity) * saturationPa(temperatureK) / MILD_DEFICIT_PA;
    }

    /** 湿球温度 K：水面靠蒸发能凉到几度，冷却塔、泼水降温都到此为止（Stull 2011 的拟合，5%～99%、−20～50 ℃ 内误差约 1 K）。 */
    public static double wetBulbK(double temperatureK, double humidity) {
        double t = temperatureK - 273.15;
        double rh = Math.max(5, Math.min(99, humidity * 100));
        return 273.15 + t * Math.atan(0.151977 * Math.sqrt(rh + 8.313659)) + Math.atan(t + rh) - Math.atan(rh - 1.676331)
                + 0.00391838 * Math.pow(rh, 1.5) * Math.atan(0.023101 * rh) - 4.686035;
    }

    private AirTemperature() {}
}
