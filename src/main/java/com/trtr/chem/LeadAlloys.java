package com.trtr.chem;

/**
 * 铅、锡、银、锌为主的金属液（docs/017 熔点表：铅 600 K，Sn 至 62% 共晶 456 K）。纯函数，百分数为重量百分数。
 * 铜为主的金属液仍交给 {@link CopperAlloy}，黄铜的锌项就在它的公式里。
 */
public final class LeadAlloys {
    public static final double LEAD_MELT_K = LeadSilverSubstances.LEAD.meltK();
    public static final double TIN_MELT_K = CopperAlloy.TIN_MELT_K;
    public static final double EUTECTIC_K = 456;
    public static final double EUTECTIC_TIN_PERCENT = 62;
    public static final double SILVER_MELT_K = LeadSilverSubstances.SILVER.meltK();
    public static final double GOLD_MELT_K = ElectricSubstances.GOLD.meltK();
    public static final double ZINC_MELT_K = LeadSilverSubstances.ZINC.meltK();
    /** 铅锭要求的纯度；带银（≥ 0.01%）的仍算粗铅，免得银被当成纯铅丢掉。 */
    public static final double LEAD_GRADE_PERCENT = 98.0;
    public static final double SILVER_TRACE_PERCENT = 0.01;
    public static final double SILVER_GRADE_PERCENT = 95.0;
    public static final double ZINC_GRADE_PERCENT = 98.0;
    public static final double SOLDER_MIN_TIN = 10.0;
    public static final double BRASS_MIN_ZINC = 5.0;

    /** 浇成锭时这份金属液算什么。 */
    public enum Cast { LEAD, CRUDE_LEAD, SOLDER, SILVER, ZINC, BRASS, LIQUATION_CAKE, OTHER }

    private static double percent(Mixture metal, Element element) {
        return metal.weightPercent(element);
    }

    /** Pb-Sn 液相线：自纯铅 600 K 线性降到 62% Sn 的共晶 456 K，再线性升到纯锡 505 K。tinPercent 是锡占铅锡之和的百分数。 */
    public static double solderLiquidus(double tinPercent) {
        double tin = Math.max(0, Math.min(100, tinPercent));
        if (tin <= EUTECTIC_TIN_PERCENT) {
            return LEAD_MELT_K - (LEAD_MELT_K - EUTECTIC_K) * tin / EUTECTIC_TIN_PERCENT;
        }
        return EUTECTIC_K + (TIN_MELT_K - EUTECTIC_K) * (tin - EUTECTIC_TIN_PERCENT) / (100 - EUTECTIC_TIN_PERCENT);
    }

    /**
     * 金属相的液相线。银、金为主取各自的熔点；铜不足一半而铅 ≥ 20% 走 Pb-Sn 曲线；锌为主取锌的熔点；
     * 其余（铜、青铜、黄铜、纯锡）与 {@link CopperAlloy#liquidus} 相同。
     */
    public static double liquidus(Mixture metal) {
        double copper = percent(metal, Element.CU);
        double lead = percent(metal, Element.PB);
        double tin = percent(metal, Element.SN);
        if (percent(metal, Element.AG) >= 50) {
            return SILVER_MELT_K;
        }
        if (percent(metal, Element.AU) >= 50) {
            return GOLD_MELT_K;
        }
        if (copper < 50 && lead >= 20) {
            return solderLiquidus(100 * tin / (lead + tin));
        }
        if (copper < 50 && percent(metal, Element.ZN) >= 50) {
            return ZINC_MELT_K;
        }
        return CopperAlloy.liquidus(metal);
    }

    public static Cast classify(Mixture metal) {
        double copper = percent(metal, Element.CU);
        double lead = percent(metal, Element.PB);
        double tin = percent(metal, Element.SN);
        double silver = percent(metal, Element.AG);
        double zinc = percent(metal, Element.ZN);
        if (silver >= SILVER_GRADE_PERCENT) return Cast.SILVER;
        if (zinc >= ZINC_GRADE_PERCENT) return Cast.ZINC;
        if (copper < 5 && lead >= 20 && tin >= SOLDER_MIN_TIN) return Cast.SOLDER;
        if (lead >= 50) {
            return lead >= LEAD_GRADE_PERCENT && silver < SILVER_TRACE_PERCENT ? Cast.LEAD : Cast.CRUDE_LEAD;
        }
        if (copper >= 20 && lead >= 20) return Cast.LIQUATION_CAKE;
        if (copper >= 50 && zinc >= BRASS_MIN_ZINC && tin < CopperAlloy.BRONZE_MIN_TIN) return Cast.BRASS;
        return Cast.OTHER;
    }

    private LeadAlloys() {}
}
