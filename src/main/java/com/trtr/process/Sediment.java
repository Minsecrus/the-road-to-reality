package com.trtr.process;

/**
 * 河搬泥沙（docs/058 冲淤）：慢下来就沉，快起来就冲。来多少泥全从水有多浑算（{@link WaterQuality}），不另记一份。纯数值，不依赖 Minecraft。
 */
public final class Sediment {
    /** 一方淤泥有多重，kg：刚沉下的细泥一吨上下，压实的沙一吨六，取中间。 */
    public static final double BLOCK_KG = 1300;
    /** 贴着河底滚的粗沙，是悬着的泥的几成；到了坝后它全留下。 */
    private static final double BED_LOAD = 0.15;
    /** 粉砂沉得多快，m/s：三十几微米的颗粒一毫米一秒（Stokes）。 */
    private static final double SETTLES = 0.001;

    /** 这股水每秒带来多少泥沙，kg：浑浊度 g/L，开阔的水一毫桶是一升。 */
    public static double carried(double gramsPerLitre, double milliBuckets) {
        return gramsPerLitre * milliBuckets / 1000 * (1 + BED_LOAD);
    }

    /**
     * 水在一片 area 平方米的水库里慢下来，悬着的泥沉得下几成：看每平方米水面每秒过多少水，比泥沉得快就来不及沉
     * （Hazen 1904 的沉淀池）。所以大水库拦得住，窄窄一道堰拦不住细泥。
     */
    public static double trapped(double milliBuckets, double area) {
        if (area <= 0) return 0;
        return 1 / (1 + WaterScale.cubicMetresPerSecond(milliBuckets) / area / SETTLES);
    }

    /** 来的泥沙一共留下多少，kg/秒。 */
    public static double kept(double gramsPerLitre, double milliBuckets, double area) {
        return carried(gramsPerLitre, milliBuckets) * (trapped(milliBuckets, area) + BED_LOAD) / (1 + BED_LOAD);
    }

    /** 闸全提起来、水库放空，河从淤泥上冲过去，每升带走多少，g（水库冲沙时的出库水，几克到几十克）。 */
    public static final double FLUSHED = 8;

    /** 河床上的东西，水流得多快才冲得动，m/s（Hjulström 图上各种土的起动流速，按涨水时的粗化河床取大的）。 */
    public enum Bed {
        SILT(0.8), SAND(0.8), EARTH(1.0), CLAY(1.3), GRAVEL(1.4), ROCK(Double.POSITIVE_INFINITY);

        public final double moves;

        Bed(double moves) {
            this.moves = moves;
        }

        /** 流速 speed 的清水从深 depth 格的河里过，最后冲到多深（Laursen 的清水冲刷，水深比 = 流速比的 6/7 次方）。冲不动是 0。 */
        public double scoured(double depth, double speed) {
            return speed <= moves ? 0 : depth * Math.pow(speed / moves, 6.0 / 7);
        }
    }

    /** 漫过去的洪水一格水能在地里留下几份河泥：水来回换几遍，一格地几毫米厚。 */
    public static final int FLOOD_MUD = 1;

    private Sediment() {}
}
