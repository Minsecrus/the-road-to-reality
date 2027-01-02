package com.trtr.process;

/** 管子一路上散多少热（docs/059）。纯数值，不依赖 Minecraft。 */
public final class PipeHeat {
    /** 光管外面空气的自然对流加上辐射，W/(m²·K)：一百度上下的铁管实测十到十五。 */
    private static final double FILM = 12;
    /** 管壁厚约五毫米。 */
    private static final double WALL = 0.005;
    /** 包上四五厘米的毡，还散这么多：毡的导热系数 0.05 W/(m·K) 上下。 */
    private static final double LAGGED = 0.1;
    /** 敞着口的槽，水面冒汽，散得比管子多：水面每平方米每度约三十瓦，槽宽三十厘米。 */
    public static final double OPEN_TROUGH = 9;

    /** 一米长、内径 diameter 米的管子，每比外面热 1 K 散几瓦。 */
    public static double wallWattsPerK(double diameter, boolean lagged) {
        return Math.PI * (diameter + 2 * WALL) * FILM * (lagged ? LAGGED : 1);
    }

    /** 液体进去 departK，外面 aroundK，一路上每度散 wattsPerK，每秒过 milliBuckets：出来几度。走得越慢凉得越透。 */
    public static double arrives(double departK, double aroundK, double wattsPerK, double milliBuckets) {
        return milliBuckets <= 0 ? aroundK : aroundK + (departK - aroundK) * Math.exp(-wattsPerK / (milliBuckets * WaterScale.HEAT_J_PER_MB_K));
    }

    private PipeHeat() {}
}
