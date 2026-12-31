package com.trtr.circuit.solve;

/**
 * 电波走多远。地波沿地面爬，频率越高、路越长，土壤吃掉得越多；天波射到电离层折回来，白天低层的电离气体把中波吃光，
 * 日落后那一层散了，中波台忽然能传几百公里——1920 年代的听众都知道晚上台多。杂音主要是远处的雷，晚上也跟着天波来。
 */
public final class Airwave {
    /**
     * 为了好玩定的：游戏里一格按 50 m 算电波的路程。真实的电台动辄几十上百公里，照一格一米算，什么机器都盖得住整张图，
     * 天线高低、功率大小就全没有意义了。天线自己的尺寸仍是一格一米。
     */
    public static final double METRES_PER_BLOCK = 50;
    /** 土壤的电导率，mS/m：湿润农田 5～10，干沙 1，海水 5000。 */
    private static final double SOIL = 5;
    /** 电离层的高度，km。 */
    private static final double LAYER_KM = 300;
    /** 垂直射上去还折得回来的最高频率，MHz：白天、夜里。 */
    private static final double CRITICAL_DAY = 8, CRITICAL_NIGHT = 4;
    /** 收音机放得过去的声音宽度，Hz。 */
    private static final double AUDIO_BAND = 5000;

    /**
     * 场强，V/m（有效值）。watts 是辐射出去的平均功率；sun 是太阳高度角的正弦，夜里是负的。
     */
    public static double field(double watts, double blocks, double hertz, double sun) {
        double km = Math.max(0.1, blocks * METRES_PER_BLOCK / 1000), megahertz = hertz / 1e6, root = Math.sqrt(watts / 1000);
        // A short aerial over good ground gives 300 mV/m at 1 km for 1 kW (Terman, Radio Engineers' Handbook, 1943);
        // van der Pol's empirical curve for what the ground takes away.
        double p = 0.582 * km * megahertz * megahertz / SOIL;
        double ground = 0.3 * root / km * (2 + 0.3 * p) / (2 + p + 0.6 * p * p);
        double slant = Math.sqrt(km * km + 4 * LAYER_KM * LAYER_KM), secant = slant / (2 * LAYER_KM);
        double critical = sun > 0 ? CRITICAL_DAY : CRITICAL_NIGHT;
        double sky = 0;
        if (megahertz < critical * secant) {
            // Absorption in the lowest layer (Davies, Ionospheric Radio, 1990, eq. 7.10), sun-lit hours only; 10 dB for the rest.
            double lost = 10;
            if (sun > 0) lost += 677.2 * secant * Math.pow(sun, 0.75) / (Math.pow(megahertz + 1.4, 1.98) + 10.2);
            sky = 0.3 * root / slant * Math.pow(10, -lost / 20);
        }
        return Math.hypot(ground, sky);
    }

    /**
     * 杂音的场强，V/m，折到收音机放得过去的那一段宽度里。1 MHz 上白天比热噪声高 50 dB、夜里 80 dB，每十倍频程低 30 dB
     * （ITU-R P.372 的温带中值，取整）；头上有雷雨再高 30 dB。
     */
    public static double noise(double hertz, double sun, boolean storm) {
        double megahertz = hertz / 1e6;
        double figure = (sun > 0 ? 50 : 80) - 30 * Math.log10(megahertz) + (storm ? 30 : 0);
        return 1e-6 * Math.pow(10, (Math.max(figure, 20) + 20 * Math.log10(megahertz) + 10 * Math.log10(AUDIO_BAND) - 95.5) / 20);
    }

    private Airwave() {}
}
