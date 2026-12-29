package com.trtr.chem;

/**
 * 青铜模块的物质（docs/016）：锡石、砷黝铜矿及其焙烧、还原产物。
 * 016 里已列出、可能被别的模块先登记的 id 用 {@link #shared} 取，避免重复登记。
 */
public final class BronzeSubstances {
    /** 锡石：砂锡的成分，极重（6.95），所以沉在河床。 */
    public static final Substance CASSITERITE = shared("cassiterite", "SnO2", 1903, Double.NaN, 0x3b2f2a, 6.95);
    /** 砒霜：738 K 以上是气体，随窑烟排出。 */
    public static final Substance ARSENIC_TRIOXIDE = shared("arsenic_trioxide", "As2O3", 585, 738, 0xf4f4f0, 3.74);
    /** 砷黝铜矿：硫化带上部的含砷铜矿。 */
    public static final Substance TENNANTITE = shared("tennantite", "Cu12As4S13", Double.NaN, Double.NaN, 0x4d5057, 4.65);
    /** 砷酸铜：焙烧时没有挥发掉的那部分砷，留在焙砂里。 */
    public static final Substance COPPER_ARSENATE = shared("copper_arsenate", "Cu3(AsO4)2", Double.NaN, Double.NaN, 0x4f8f7a, 5.2);
    /** 砷化铜：溶在铜液里的砷，算金属相。 */
    public static final Substance COPPER_ARSENIDE = shared("copper_arsenide", "Cu3As", 1100, Double.NaN, 0xb9b4a8, 7.5);

    private static Substance shared(String id, String formula, double meltK, double boilK, int color, double density) {
        Substance existing = TRTRSubstances.byId(id);
        return existing != null ? existing : TRTRSubstances.define(id, formula, meltK, boilK, color, density);
    }

    public static java.util.List<Substance> all() {
        return java.util.List.of(CASSITERITE, ARSENIC_TRIOXIDE, TENNANTITE, COPPER_ARSENATE, COPPER_ARSENIDE);
    }

    private BronzeSubstances() {}
}
