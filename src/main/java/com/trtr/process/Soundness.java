package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 铸件里的空洞（docs/014 铸铁）。纯数值，都是体积百分数。
 *
 * <pre>
 * 缩孔  金属凝固要缩。最后凝住的那一块没有金属来补，就空在里面。冒口是多浇的一截，凝得比铸件晚，把自己的金属让给它，
 *       冷了锯掉回炉。白口铁、钢缩得多，要大冒口；灰口铁凝固时析出石墨，石墨占地方，差不多自己补上。
 * 气孔  型砂里的水碰上铁水成汽，薄件来得及跑掉，厚件凝得慢，吹进金属里。砂型烘干就没有。
 * </pre>
 */
public final class Soundness {
    /** 一只冒口多浇铸件的这么多。 */
    public static final double RISER = 0.25;
    public static final int MAX_RISERS = 3;
    /** 圆柱形的冒口至多把自己的一成四让给铸件，再多它自己先空了（铸造手册的老数）。 */
    private static final double RISER_YIELDS = 14;

    /** 空洞少到这个数，不影响什么，片子上也只是几个针尖。 */
    public static final double SOUND = 0.5;

    /**
     * 这种金属从液体到凝住缩多少。白口铁约 5%；灰口铁每 1% 碳析成石墨，胀回 1.25；钢连同过热约 6%；铜 4.9%，黄铜 6%，锡青铜 4.5%。
     */
    public static double shrinkage(Mixture metal) {
        if (metal.weightPercent(Element.FE) >= 50) {
            double carbon = IronProperties.carbonPercent(metal);
            if (carbon < 2) return 6;
            double grey = Math.clamp((CastIron.siliconPercent(metal) - 0.5) / (Gunnery.SOUND_SILICON_PERCENT - 0.5), 0, 1);
            return Math.max(0, 5 - 1.25 * carbon * grey);
        }
        double copper = metal.weightPercent(Element.CU);
        if (copper < 50) return 5;
        return 4.9 + 0.035 * metal.weightPercent(Element.ZN) - 0.04 * metal.weightPercent(Element.SN);
    }

    /** risers 只冒口补得上多少。冒口自己也在缩，缩得越多的金属，越要大冒口。 */
    public static double fed(int risers, double shrinkage) {
        return risers * RISER * Math.max(0, RISER_YIELDS - shrinkage);
    }

    /** 缩孔。 */
    public static double cavity(Mixture metal, int risers) {
        double shrinkage = shrinkage(metal);
        return Math.max(0, shrinkage - fed(risers, shrinkage));
    }

    /** 气孔：砂型还带着 wetness（0～1，刚舂好的湿型是 1）的水，铸件多厚。 */
    public static double blowholes(CastForm form, double wetness) {
        return Math.max(0, wetness) * 0.6 * Math.max(0, form.modulus() - 0.5);
    }

    /** 砂型晾干要多少秒，平原上平均的天气；厚件的砂箱也厚。烘一下就快。 */
    public static double dryingSeconds(CastForm form) {
        return 120 * (1 + form.modulus() / 2);
    }

    // ---- 受了力的铸件从空洞那里裂开

    /**
     * 缸里每秒顶着 atm 个大气压一下一下地推，空洞占 voids（%）的气缸，一秒裂开几成。应力在孔边上成倍地高，裂缝扩展的快慢
     * 随应力的三次方涨（Paris 定律，铸铁的指数约 3～4）。五个大气压、空洞 1% 的缸能用三十个钟头。
     */
    public static double cracking(double voids, double atm) {
        if (voids < SOUND || atm <= 0) return 0;
        return Math.pow(voids * atm / 5, 3) / (30 * 3600);
    }

    /** 轧一道，空洞占 voids 的轧辊断的机会：辊子一圈一圈地弯，断口从孔里开始。 */
    public static double rollBreaks(double voids) {
        return voids < SOUND ? 0 : Math.min(0.5, 0.002 * voids * voids * voids);
    }

    /** 敲一敲听得出空洞的门槛，%：小的听不出来，要照片子。 */
    public static final double HEARD = 1.5;

    private Soundness() {}
}
