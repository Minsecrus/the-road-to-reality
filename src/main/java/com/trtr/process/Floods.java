package com.trtr.process;

import java.util.Arrays;

/**
 * 雨怎么变成洪水（docs/058 洪水）。纯数值，不依赖 Minecraft。
 *
 * <p>雨落在山里，先涨的是小溪，大河要等上游各处的水都走到才涨，涨得晚，也涨得平缓。用一串一模一样的小水库接力来算
 * （Nash 1957 的瞬时单位线就是这样推出来的）：雨进第一个，一个往下一个漏，河越大排得越靠后。多少水进去多少水出来。
 */
public final class Floods {
    /** 一串水库的长度，和每一个漏空的时间尺度，秒。排到最后的大河比山里的小溪晚大半天。 */
    private static final int STEPS = 12;
    private static final double STEP_SECONDS = 75;
    /** 雨停以后地里的水退下去的时间尺度，秒：现实里这么大的流域两三天，这里半天。 */
    private static final double RECESSION_SECONDS = 600;
    /** 雷暴的雨下得比平常的雨大一倍。 */
    public static final double THUNDER = 2;
    /** 常年平均的那点湿。 */
    public static final double USUAL = 0.16;
    /** 没有雨时靠地下水维持的流量，占常年平均的几成；下透了雨能涨到三倍半。原版平均六分之一的时间在下雨，合起来正好是一。 */
    private static final double BASE_FLOW = 0.5, STORM_FLOW = 3.0;

    /** 流域的湿：0 是旱透了，1 是平常的雨下透了，雷暴能到 2。 */
    private final double[] wet = new double[STEPS + 1];

    public Floods() {
        Arrays.fill(wet, USUAL);
    }

    /** 过了 seconds 秒，这一段下着 rain 那么大的雨（0 没有，1 平常的雨，{@link #THUNDER} 雷暴）。 */
    public void step(double rain, double seconds) {
        for (double left = seconds; left > 0; left -= 10) { // a long step would overshoot
            double part = Math.min(10, left);
            wet[0] += (rain - wet[0]) * part / RECESSION_SECONDS;
            for (int i = 1; i < wet.length; i++) wet[i] += (wet[i - 1] - wet[i]) * part / STEP_SECONDS;
        }
    }

    /** 雨水晚到 lag 秒的那条河，流域有多湿。 */
    public double wet(double lag) {
        double at = Math.clamp(lag / STEP_SECONDS, 0, STEPS);
        int i = Math.min(STEPS - 1, (int) at);
        return wet[i] + (wet[i + 1] - wet[i]) * (at - i);
    }

    /** 那条河眼下的流量是常年平均的几倍。 */
    public double times(double lag) {
        return BASE_FLOW + STORM_FLOW * wet(lag);
    }

    /** 照现在这样下（或者不下）seconds 秒以后的样子。 */
    public Floods ahead(double rain, double seconds) {
        Floods later = new Floods();
        System.arraycopy(wet, 0, later.wet, 0, wet.length);
        later.step(rain, seconds);
        return later;
    }

    public double[] saved() {
        return wet.clone();
    }

    /** 读存档；从前只记着一个数，就当处处都那么湿。 */
    public void restore(double... saved) {
        for (int i = 0; i < wet.length; i++) wet[i] = saved[Math.min(i, saved.length - 1)];
    }

    /**
     * 上游最远的雨走到这里要多久，秒。流域面积由平均流量倒推（每平方公里每秒十升），最长的那条水路由面积推（Hack 1957），
     * 洪水波每秒走一米半，时间再按七十二倍压。
     */
    public static double lagSeconds(double meanMb) {
        double squareKilometres = WaterScale.cubicMetresPerSecond(meanMb) / 0.01;
        return 1.4 * Math.pow(Math.max(0, squareKilometres), 0.6) * 1000 / 1.5 / WaterScale.DAY_COMPRESSION;
    }

    /** 浑水走在洪峰前面：头一场大雨把浮土先冲下来（河流的含沙量多半在涨水时最大），早到这么多。 */
    public static final double MUD_LEADS = 0.7;

    /**
     * 流量到常年平均的这么多倍，河槽就满了，再多就漫岸。现实里一两年一遇（Wolman、Miller 1960）；照原版下雨的长短，
     * 这里大约下四五场长雨漫一次，雷暴下久了一定漫。为玩法选的数。
     */
    public static final double BANKFULL = 2.7;
    /** 河槽满着的时候有多深，格：按看得见的河床，原版五六格。按流量算的河要浅得多，那是流域缩小了的缘故。 */
    private static final double CHANNEL = 5;
    /** 同一处河水的深随流量的 0.4 次方涨（Leopold、Maddock 1953）。 */
    private static final double DEEPENS = 0.4;

    /** 水面比岸高几格；负数是离漫岸还差几格。times 是流量是常年平均的几倍。 */
    public static double stage(double times) {
        return CHANNEL * (Math.pow(Math.max(0, times) / BANKFULL, DEEPENS) - 1);
    }

    /** 漫岸的水铺几层。不到两成格的只是湿了岸边。 */
    public static int layers(double stage) {
        return stage < SHALLOW ? 0 : (int) Math.ceil(stage - SHALLOW);
    }

    private static final double SHALLOW = 0.2;

    /** 河槽里的水有满槽的几成深，百分数：过了一百就漫岸。 */
    public static double percent(double times) {
        return 100 * (1 + stage(times) / CHANNEL);
    }
}
