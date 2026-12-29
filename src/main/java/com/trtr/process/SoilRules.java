package com.trtr.process;

/**
 * 土壤肥力（docs/020 第三节）。纯规则：最小因子律、带走量、各种恢复手段、群系初始值。
 */
public final class SoilRules {
    public static final double MAX_NUTRIENT = 100;
    public static final double MIN_PH = 4;
    public static final double MAX_PH = 9;
    /** pH 偏离适宜范围这么多时产量归零，其间线性。 */
    public static final double PH_TOLERANCE = 1.5;
    /** 一季的长度（游戏日），休耕按季结算。 */
    public static final int SEASON_DAYS = 4;
    public static final double FALLOW_N_PER_SEASON = 8;
    /** 没有记录休耕起始日。 */
    public static final long NOT_FALLOW = -1;

    /**
     * 一块耕地。leach 是带走量的倍数（丛林表层 4：一季就耗尽）；burned 记录刀耕火种已用过；
     * fallowSince 是上次收获的游戏日，种上作物后为 NOT_FALLOW。
     */
    public record Soil(double n, double p, double k, double ph, double leach, boolean burned, long fallowSince) {
        public Soil {
            n = clamp(n, 0, MAX_NUTRIENT);
            p = clamp(p, 0, MAX_NUTRIENT);
            k = clamp(k, 0, MAX_NUTRIENT);
            ph = clamp(ph, MIN_PH, MAX_PH);
        }

        public Soil withFallowSince(long day) {
            return new Soil(n, p, k, ph, leach, burned, day);
        }
    }

    /** 作物的需求与带走量。带走量为负表示固氮。 */
    public record Needs(double needN, double needP, double needK, double takeN, double takeP, double takeK,
            double phMin, double phMax) {}

    /** 需求档：需求量、每次收获带走量。 */
    public enum Level {
        NEGATIVE(0, -15), LOW(25, 7), MEDIUM(50, 14), HIGH(70, 20);

        public final double need;
        public final double take;

        Level(double need, double take) {
            this.need = need;
            this.take = take;
        }
    }

    public static Needs needs(Level n, Level p, Level k, double phMin, double phMax) {
        return new Needs(n.need, p.need, k.need, n.take, p.take, k.take, phMin, phMax);
    }

    /** 群系类别的初始肥力。 */
    public enum BiomeClass {
        /** 草原、河漫滩：高。 */
        FERTILE(80, 80, 80, 6.8, 1),
        /** 丛林：表层高，但一季就耗尽。 */
        JUNGLE(60, 60, 60, 6.0, 4),
        /** 沙地、针叶林：酸而贫。 */
        POOR(35, 30, 35, 5.2, 1),
        /** 其余。 */
        ORDINARY(60, 55, 60, 6.5, 1);

        private final Soil soil;

        BiomeClass(double n, double p, double k, double ph, double leach) {
            soil = new Soil(n, p, k, ph, leach, false, NOT_FALLOW);
        }

        public Soil initial() {
            return soil;
        }
    }

    /** 肥料与改良剂：恢复肥力表里的每一行。 */
    public enum Fertilizer {
        MANURE(12, 5, 8, 0),
        WOOD_ASH(0, 0, 20, 0.3),
        BONE_MEAL(0, 25, 0, 0),
        RIVER_MUD(6, 4, 0, 0),
        LIME(0, 0, 0, 1.0),
        /** 石膏：只把偏碱的地往中性拉，见 {@link #apply}。 */
        GYPSUM(0, 0, 0, -0.5),
        NITRE(40, 0, 0, 0),
        GUANO(30, 30, 0, 0),
        SUPERPHOSPHATE(0, 50, 0, 0),
        AMMONIUM_SULFATE(50, 0, 0, -0.4),
        THOMAS_PHOSPHATE(0, 35, 0, 0.3),
        POTASH(0, 0, 50, 0),
        SYNTHETIC_NITROGEN(60, 0, 0, 0);

        public final double n;
        public final double p;
        public final double k;
        public final double ph;

        Fertilizer(double n, double p, double k, double ph) {
            this.n = n;
            this.p = p;
            this.k = k;
            this.ph = ph;
        }
    }

    public static final double BURN_K = 30;
    public static final double BURN_P = 10;
    public static final double BURN_PH = 0.5;
    public static final double GYPSUM_NEUTRAL_PH = 7.5;

    /** 施肥的结果：新的土壤，以及超过 100 而流失的部分。 */
    public record Applied(Soil soil, double overflowN, double overflowP, double overflowK) {
        public double overflow() {
            return overflowN + overflowP + overflowK;
        }
    }

    public static double satisfaction(double content, double need) {
        return need <= 0 ? 1 : Math.min(1, content / need);
    }

    public static double phFactor(double ph, double min, double max) {
        double off = ph < min ? min - ph : ph > max ? ph - max : 0;
        return Math.max(0, 1 - off / PH_TOLERANCE);
    }

    /** 产量系数 = min(N, P, K 各自的满足度) × pH 系数。 */
    public static double yieldFactor(Soil soil, Needs crop) {
        double least = Math.min(satisfaction(soil.n(), crop.needN()),
                Math.min(satisfaction(soil.p(), crop.needP()), satisfaction(soil.k(), crop.needK())));
        return least * phFactor(soil.ph(), crop.phMin(), crop.phMax());
    }

    /** 收获一次：扣去带走量（固氮作物是加），并从这一天起算休耕。 */
    public static Soil harvest(Soil soil, Needs crop, long today) {
        return new Soil(soil.n() - take(crop.takeN(), soil), soil.p() - take(crop.takeP(), soil),
                soil.k() - take(crop.takeK(), soil), soil.ph(), soil.leach(), soil.burned(), today);
    }

    private static double take(double amount, Soil soil) {
        return amount > 0 ? amount * soil.leach() : amount;
    }

    /** 种上作物：把休耕的整季数折成氮，然后结束休耕。 */
    public static Soil plant(Soil soil, long today) {
        if (soil.fallowSince() == NOT_FALLOW) {
            return soil;
        }
        long seasons = Math.max(0, today - soil.fallowSince()) / SEASON_DAYS;
        return new Soil(soil.n() + seasons * FALLOW_N_PER_SEASON, soil.p(), soil.k(), soil.ph(), soil.leach(),
                soil.burned(), NOT_FALLOW);
    }

    public static Applied apply(Soil soil, Fertilizer fertilizer) {
        double ph = soil.ph() + fertilizer.ph;
        if (fertilizer == Fertilizer.GYPSUM) {
            ph = soil.ph() > GYPSUM_NEUTRAL_PH ? Math.max(GYPSUM_NEUTRAL_PH, soil.ph() + fertilizer.ph) : soil.ph();
        }
        return add(soil, fertilizer.n, fertilizer.p, fertilizer.k, ph, soil.burned());
    }

    /** 刀耕火种：一块地只生效一次。 */
    public static Applied slashAndBurn(Soil soil) {
        if (soil.burned()) {
            return new Applied(soil, 0, 0, 0);
        }
        return add(soil, 0, BURN_P, BURN_K, soil.ph() + BURN_PH, true);
    }

    private static Applied add(Soil soil, double n, double p, double k, double ph, boolean burned) {
        double newN = soil.n() + n;
        double newP = soil.p() + p;
        double newK = soil.k() + k;
        return new Applied(new Soil(newN, newP, newK, ph, soil.leach(), burned, soil.fallowSince()),
                Math.max(0, newN - MAX_NUTRIENT), Math.max(0, newP - MAX_NUTRIENT), Math.max(0, newK - MAX_NUTRIENT));
    }

    /** 把产量系数落到整数个掉落物上；小数部分按 roll（0～1）决定进位。 */
    public static int scaledCount(int count, double factor, double roll) {
        double exact = count * Math.max(0, Math.min(1, factor));
        int whole = (int) Math.floor(exact);
        return whole + (roll < exact - whole ? 1 : 0);
    }

    static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private SoilRules() {}
}
