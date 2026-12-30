package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/** 赤泥（docs/014 拜耳法、docs/018 废物）：溶出铝以后剩下的铁、黏土、硅，带着残碱的稀泥。纯 Java。 */
public final class RedMudRules {
    /** 一层（一件）赤泥，mol。一块铝土矿正好剩下一件。 */
    public static final double MOL_PER_LAYER = 5;
    public static final int MAX_LAYERS = 4;
    /** 赤泥里的氧化铁至少占这么多，黏土和硅至少占这么多。 */
    public static final double MIN_IRON_SHARE = 0.25;
    public static final double MIN_SILICATE_SHARE = 0.25;
    /** 泥淹过的耕地偏碱到这个 pH，撒石膏能拉回来。 */
    public static final double DROWNED_SOIL_PH = 9.0;
    /** 一层泥流进水里算多少废水当量：悬着的泥，加上带的残碱。 */
    public static final double WATER_UNITS_PER_LAYER = 2;
    /** 漏泥以后再过这么多次随机刻（每次平均一分多钟）坝才垮。 */
    public static final int SEEPS_BEFORE_BREACH = 3;

    /** 一块中品位铝土矿溶完剩下的：氧化铁 2、高岭石 1、石英 2。 */
    public static Mixture standard() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, 2).plus(TRTRSubstances.KAOLINITE, 1).plus(TRTRSubstances.SILICA, 2);
    }

    /** 这份沉淀是不是赤泥。 */
    public static boolean isRedMud(Mixture sediment) {
        double total = sediment.totalMoles();
        return total > 0 && sediment.amountOf(TRTRSubstances.HEMATITE) >= MIN_IRON_SHARE * total
                && sediment.amountOf(TRTRSubstances.KAOLINITE) + sediment.amountOf(TRTRSubstances.SILICA) >= MIN_SILICATE_SHARE * total;
    }

    /** 泥面以下 depth 块深处的坝要多厚：土坝每两块深一格，石坝、砖坝每四块深一格。 */
    public static int damThickness(int depth, boolean masonry) {
        int per = masonry ? 4 : 2;
        return (Math.max(1, depth) + per - 1) / per;
    }

    /**
     * 有 layers 层的泥要不要往旁边流一层：旁边至少低两层才摊过去；旁边是个落差（底下也空着）时低一层就漫下去。
     */
    public static boolean spreads(int layers, int beside, boolean drop) {
        return layers - beside >= (drop ? 1 : 2);
    }

    private RedMudRules() {}
}
