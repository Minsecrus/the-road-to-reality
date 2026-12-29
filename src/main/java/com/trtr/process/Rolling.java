package com.trtr.process;

/**
 * 轧制（docs/014 轧制、018 负载）：轧机 3 kW，3 秒 1 件。热钢锭进，板、型材、轨出。
 * 轧辊是铸铁件，要装两根。钢轨和工字梁要没有夹渣的钢（熔炼过的）；熟铁只能轧板、角钢和管。
 */
public final class Rolling {
    public static final double WATTS = 3000;
    public static final double SECONDS = 3;
    public static final double MIN_K = 1100;
    public static final int ROLLS = 2;
    /** 型钢允许的夹渣，质量 %。 */
    public static final double SECTION_MAX_SLAG_PERCENT = 1.0;

    /** 产品：用几根钢条（每根 10 mol 铁）、出几件、是否必须是无渣的钢。 */
    public enum Product {
        PLATE(1, 1, false), ANGLE(1, 1, false), PIPE(1, 1, false), BEAM(2, 1, true), RAIL(2, 1, true);

        private final int bars;
        private final int count;
        private final boolean needsCleanSteel;

        Product(int bars, int count, boolean needsCleanSteel) {
            this.bars = bars;
            this.count = count;
            this.needsCleanSteel = needsCleanSteel;
        }

        public int bars() {
            return bars;
        }

        public int count() {
            return count;
        }

        public boolean needsCleanSteel() {
            return needsCleanSteel;
        }

        public Product next() {
            return values()[(ordinal() + 1) % values().length];
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Refusal { NONE, TOO_COLD, TOO_FEW, SLAGGY, NO_ROLLS }

    public static Refusal check(Product product, int bars, double temperatureK, double slagPercent, int rolls) {
        if (rolls < ROLLS) return Refusal.NO_ROLLS;
        if (bars < product.bars()) return Refusal.TOO_FEW;
        if (temperatureK < MIN_K) return Refusal.TOO_COLD;
        if (product.needsCleanSteel() && slagPercent > SECTION_MAX_SLAG_PERCENT) return Refusal.SLAGGY;
        return Refusal.NONE;
    }

    private Rolling() {}
}
