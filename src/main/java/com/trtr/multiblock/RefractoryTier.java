package com.trtr.multiblock;

/** 炉衬耐温等级（docs/013 炉体耐温、docs/017 耐火与结构）。方块标签 trtr:refractory/tier_N。 */
public enum RefractoryTier {
    /** 夯土、散石。 */
    TIER_1(1350),
    /** 红砖。 */
    TIER_2(1500),
    /** 耐火砖。 */
    TIER_3(1850),
    /** 硅砖。 */
    TIER_4(2000),
    /** 镁砖、白云石砖。 */
    TIER_5(2100);

    private final double ratingK;

    RefractoryTier(double ratingK) {
        this.ratingK = ratingK;
    }

    public double ratingK() {
        return ratingK;
    }

    public int number() {
        return ordinal() + 1;
    }

    /** 标签路径，如 refractory/tier_3。 */
    public String tagPath() {
        return "refractory/tier_" + number();
    }
}
