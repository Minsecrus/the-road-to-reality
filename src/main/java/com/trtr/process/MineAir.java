package com.trtr.process;

/**
 * 井下空气的规则（docs/019「通风」）。空气按连通空间记账：每格 40 mol 气体，新鲜空气含氧 21%。
 * 记的是氧气亏空（mol）和 CO、CO₂、瓦斯的量；这里只有数值规则，不碰世界。
 */
public final class MineAir {
    /** 每格空气的量，mol（与 {@link GasRules} 的浓度单位一致）。 */
    public static final double AIR_MOL_PER_CELL = 40;
    public static final double FRESH_OXYGEN = 0.21;
    /** 低于它火把变暗、易灭，人行动迟缓。 */
    public static final double DIM_OXYGEN = 0.17;
    /** 低于它火把熄灭，人窒息。 */
    public static final double OUT_OXYGEN = 0.12;
    /** 洪泛上限：超过即视为通风良好的大洞。 */
    public static final int SPACE_LIMIT = 4096;

    // —— 耗氧，mol O₂/秒 ——
    public static final double TORCH_OXYGEN = 0.05;
    public static final double LAMP_OXYGEN = 0.02;
    /** 柴堆、营火、通风炉。 */
    public static final double FIRE_OXYGEN = 0.5;
    /** 人和牲畜的呼吸，很慢。 */
    public static final double BREATH_OXYGEN = 0.005;

    /** 煤层暴露面每面每分钟放出的瓦斯，mol。 */
    public static final double FIREDAMP_PER_FACE_MINUTE = 0.05;

    // —— 换气，每分钟换掉的比例 ——
    public static final double OPENING_EXCHANGE = 0.05;
    public static final double DRAUGHT_EXCHANGE = 0.30;
    public static final double FURNACE_EXCHANGE = 0.60;
    public static final double FAN_EXCHANGE = 0.90;
    public static final double FAN_WATTS = 500;
    /** 自然风流取 30% 时的高差；高差越大越强，封顶两倍。 */
    public static final int DRAUGHT_REFERENCE_HEIGHT = 8;
    public static final double MAX_EXCHANGE = 0.95;
    /** 风流经过的路线两侧这么多格以内算有风。 */
    public static final int SWEEP_RADIUS = 4;

    // —— 瓦斯 ——
    public static final double LOWER_EXPLOSIVE = 0.05;
    public static final double UPPER_EXPLOSIVE = 0.15;
    /** 爆炸里烧成 CO 的甲烷比例（爆后气）。 */
    public static final double AFTERDAMP_CO_SHARE = 0.3;

    // —— 其余阈值 ——
    /** CO₂ 到这个比例呼吸急促，到 {@link #CO2_HARM} 伤害。 */
    public static final double CO2_NOTICE = 0.03;
    public static final double CO2_HARM = 0.08;
    /** 笼中鸟比人敏感：CO 到人有征兆的一半、氧气低于 18% 就倒下。 */
    public static final double BIRD_OXYGEN = 0.18;
    public static final double BIRD_CO_FACTOR = 0.5;

    /** 空间里的含氧比例。瓦斯把空气挤走，所以再乘 (1 − 瓦斯比例)。 */
    public static double oxygenFraction(double deficitMol, int cells, double methaneFraction) {
        if (cells <= 0) return FRESH_OXYGEN;
        double base = FRESH_OXYGEN - deficitMol / (AIR_MOL_PER_CELL * cells);
        return Math.max(0, base * (1 - clamp(methaneFraction, 0, 1)));
    }

    /** 空间里最多能欠多少氧，mol。 */
    public static double maxDeficit(int cells) {
        return FRESH_OXYGEN * AIR_MOL_PER_CELL * cells;
    }

    /** 浓度（mol/格）换成体积比例。 */
    public static double fraction(double molPerCell) {
        return molPerCell / AIR_MOL_PER_CELL;
    }

    /** 自然风流的强度：高差 8 格为 1，按高差线性，0.5～2。没有高差为 0。 */
    public static double draughtStrength(int heightDifference) {
        if (heightDifference < 1) return 0;
        return clamp(heightDifference / (double) DRAUGHT_REFERENCE_HEIGHT, 0.5, 2);
    }

    /**
     * 每分钟换掉的空气比例。
     * @param openings 通地表的开口数
     * @param heightDifference 最高与最低开口的高差
     * @param swept 风流扫到的格子占空间的比例（风门、风墙把风引到工作面，这个数才大）
     * @param furnaceLit 井下点着通风炉（要两个开口才拔得起风）
     * @param fanRatio 风机的出力比例 0～1（要至少一个开口）
     */
    public static double exchangePerMinute(int openings, int heightDifference, double swept, boolean furnaceLit, double fanRatio) {
        if (openings <= 0) return 0;
        double diffusion = Math.min(0.5, openings * OPENING_EXCHANGE);
        double forced = 0;
        if (openings >= 2) {
            forced = Math.min(FURNACE_EXCHANGE, DRAUGHT_EXCHANGE * draughtStrength(heightDifference));
            if (furnaceLit) forced = Math.max(forced, FURNACE_EXCHANGE);
        }
        forced = Math.max(forced, FAN_EXCHANGE * clamp(fanRatio, 0, 1));
        double total = 1 - (1 - diffusion) * (1 - forced * clamp(swept, 0, 1));
        return Math.min(MAX_EXCHANGE, total);
    }

    /** 把每分钟换掉的比例折成每秒留下的比例。 */
    public static double keepPerSecond(double exchangePerMinute) {
        return Math.pow(1 - clamp(exchangePerMinute, 0, MAX_EXCHANGE), 1.0 / 60);
    }

    /** 火焰烧出的碳里成 CO 的比例：小火焰（火把、灯）在好空气里烧得干净，大火总有一成；缺氧时都升到五成。 */
    public static double carbonMonoxideShare(double oxygenFraction, boolean largeFire) {
        double starved = clamp((FRESH_OXYGEN - oxygenFraction) / (FRESH_OXYGEN - OUT_OXYGEN), 0, 1);
        double base = largeFire ? 0.1 : 0;
        if (!largeFire && oxygenFraction >= DIM_OXYGEN) return 0;
        return base + (0.5 - base) * starved;
    }

    /** 耗掉 oxygenMol 的氧烧碳，得到的 {CO, CO₂}，mol。 */
    public static double[] combustionGases(double oxygenMol, double coShare) {
        // C + O2 -> CO2 用 1 份氧；2C + O2 -> 2CO 每份 CO 用半份氧
        double carbon = oxygenMol / (1 - coShare / 2);
        return new double[] {carbon * coShare, carbon * (1 - coShare)};
    }

    public static boolean explosive(double methaneFraction) {
        return methaneFraction >= LOWER_EXPLOSIVE && methaneFraction <= UPPER_EXPLOSIVE;
    }

    /** 安全灯的焰高：0 正常，1 有瓦斯（≥1%），2 爆炸限内，3 超过上限（蓝色长焰）。 */
    public static int flameHeight(double methaneFraction) {
        if (methaneFraction > UPPER_EXPLOSIVE) return 3;
        if (methaneFraction >= LOWER_EXPLOSIVE) return 2;
        return methaneFraction >= 0.01 ? 1 : 0;
    }

    /** 瓦斯爆炸之后：{CO, CO₂, 耗掉的 O₂}，mol。 */
    public static double[] afterdamp(double methaneMol) {
        double toMonoxide = methaneMol * AFTERDAMP_CO_SHARE;
        double toDioxide = methaneMol - toMonoxide;
        return new double[] {toMonoxide, toDioxide, 1.5 * toMonoxide + 2 * toDioxide};
    }

    /** 爆炸威力（原版爆炸半径）：2～6。 */
    public static float explosionPower(double methaneMol) {
        return (float) clamp(2 + Math.sqrt(Math.max(0, methaneMol)) / 2, 2, 6);
    }

    /** 一次爆破（半径 radius 的爆炸）的炮烟：{CO, CO₂}，mol。 */
    public static double[] blastFumes(double radius) {
        return new double[] {3 * Math.max(0, radius), 6 * Math.max(0, radius)};
    }

    public static boolean birdFalls(double oxygenFraction, double coMolPerCell, double methaneFraction) {
        return oxygenFraction < BIRD_OXYGEN || methaneFraction > UPPER_EXPLOSIVE
                || coMolPerCell >= GasRules.Hazard.CARBON_MONOXIDE.notice() * BIRD_CO_FACTOR;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private MineAir() {}
}
