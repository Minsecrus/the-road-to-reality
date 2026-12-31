package com.trtr.process;

/**
 * 移民的规则（docs/021 三）：吸引力与人口上限、每日需求与满意度、工作效率、离开条件。
 * 纯数值，不依赖 Minecraft；接线在 com.trtr.settler。
 */
public final class SettlerRules {
    /** 每隔几个游戏日判定一次移民到来。 */
    public static final int ARRIVAL_INTERVAL_DAYS = 5;
    /** 营火广场：篝火周围这么多格内要有床位。 */
    public static final int PLAZA_RADIUS = 8;
    public static final int PLAZA_MIN_BEDS = 3;
    public static final int MAX_PARTY = 3;
    /** 还没有居民时，吸引力公式里"已有居民的满意度"一项取的中性值。 */
    public static final double NEUTRAL_SATISFACTION = 50;
    /** 一份口粮折合的饱食度点数（一个面包）。 */
    public static final int RATION_NUTRITION = 5;
    public static final int STARVE_DAYS = 3;
    public static final int UNHAPPY_LEVEL = 20;
    public static final int UNHAPPY_DAYS = 5;
    /** 等级 ≥ 2：每 10 人·日 1 份盐。 */
    public static final double SALT_PER_PERSON_DAY = 0.1;
    public static final int SALT_MIN_LEVEL = 2;
    public static final int COMFORT_MIN_LEVEL = 2;
    public static final int WAGE_MIN_LEVEL = 5;
    /** 每个居民每日的工资，按价值计（1 = 一个人·日的口粮）。 */
    public static final double DAILY_WAGE = 1.0;
    /** 熟练度在这么多个工作日后到顶。 */
    public static final int SKILL_FULL_DAYS = 20;
    /** 居民重伤致死：全体满意度 −20，之后每日回升这么多。 */
    public static final int DEATH_PENALTY = 20;
    public static final int PENALTY_RECOVERY_PER_DAY = 4;
    /** 行商开始到访的人口，以及到访间隔。 */
    public static final int TRADER_MIN_POPULATION = 12;
    public static final int TRADER_INTERVAL_DAYS = 3;

    /** 受一次这么重的伤（点，不算怪物打的）算工伤。 */
    public static final float INJURY_DAMAGE = 1.0F;
    /** 工伤停工几天；中毒、污染致病停工几天。 */
    public static final int INJURY_DAYS = 2;
    public static final int SICK_DAYS = 3;
    /** 没有医馆每晚养好 1 天，有医馆 2 天。 */
    public static final int INFIRMARY_RECOVERY = 2;

    /** 聚落没加载的日子，回来时最多补这么多天：再久的话人早就自己另想办法了，也免得一次算上几百天。 */
    public static final int MAX_CATCH_UP_DAYS = 30;
    /** 喝脏井水：每天六个人里病倒一个；一场病三天，长此以往约有一半人躺着。 */
    public static final int FOUL_WATER_SHARE = 6;
    /** 一个人一天喝的井水，按瓶算（汞的剂量每瓶每档 {@link ChronicLoad#MERCURY_PER_TAINT}）。 */
    public static final int DRINKS_PER_DAY = 5;
    /** 同一口坏井隔几天再提醒一次。 */
    public static final int WATER_WARNING_DAYS = 3;
    /** 游戏里的一天是多少秒：补算时慢性负荷按它消退。 */
    public static final int SECONDS_PER_DAY = 1200;

    static final int BASE_SATISFACTION = 60;

    /**
     * 过了一夜之后还要停工几天：先养好一些（有医馆快一倍），再记上今天新添的伤和病。
     * 伤和病不叠加，取要养得久的那个。
     */
    public static int offWorkAfterNight(int offWorkDays, boolean infirmary, boolean injured, boolean sick) {
        int left = Math.max(0, offWorkDays - (infirmary ? INFIRMARY_RECOVERY : 1));
        if (injured) left = Math.max(left, INJURY_DAYS);
        if (sick) left = Math.max(left, SICK_DAYS);
        return left;
    }

    /** 吸引力 = 空床位 × 2 + 余粮（人·日）× 0.2 + 已有居民的满意度 − 污染 × 0.5。 */
    public static double attraction(int emptyBeds, double surplusRationDays, double satisfaction, double pollution) {
        return emptyBeds * 2 + surplusRationDays * 0.2 + satisfaction - pollution * 0.5;
    }

    /** 上限人口 = 文明等级 × 6 + 4。 */
    public static int populationCap(int civLevel) {
        return Math.max(0, civLevel) * 6 + 4;
    }

    /** 吸引力对应的小队人数：不足 40 不来，40 起 1 人，70 起 2 人，100 起 3 人。 */
    public static int partySize(double attraction) {
        if (attraction < 40) return 0;
        if (attraction < 70) return 1;
        return attraction < 100 ? 2 : MAX_PARTY;
    }

    /** 这次判定来几个人：要文明等级 ≥ 1、有营火广场，且不超过空床位和人口上限。 */
    public static int arrivals(int civLevel, boolean plaza, int emptyBeds, int population, double attraction) {
        if (civLevel < 1 || !plaza || emptyBeds <= 0) {
            return 0;
        }
        int room = populationCap(civLevel) - population;
        return Math.max(0, Math.min(partySize(attraction), Math.min(emptyBeds, room)));
    }

    /** 有床有顶但没有门的住处：不算没有住所（−30），算住得差。规格只写了整项，这个数是本模块定的。 */
    public static final int DOORLESS_PENALTY = 10;
    /** 等级 ≥ 2 居住区没有水井（规格："居住区必需"，没给数）。 */
    public static final int NO_WELL_PENALTY = 10;
    public static final int WELL_MIN_LEVEL = 2;
    /** 夜间居住区有照明、有围墙（等级 ≥ 2）：和衣物、陶器一样算一项舒适。 */
    public static final int SAFE_BONUS = 5;
    /** 集市上买得到东西（人口 ≥ 30）。 */
    public static final int MARKET_BONUS = 5;
    /** 集市上货色齐全（{@link HouseholdRules#GOOD_CHOICE} 类以上）再加这么多。 */
    public static final int CHOICE_BONUS = 5;
    /** 聚落成长（docs/021 聚落成长表）的人口门槛。 */
    public static final int SELF_HELP_POPULATION = 5;
    public static final int STEWARD_POPULATION = 20;
    public static final int MARKET_POPULATION = 30;
    public static final int NEIGHBOUR_POPULATION = 50;
    /** 邻近聚落离多远。 */
    public static final int NEIGHBOUR_MIN_DISTANCE = 800;
    public static final int NEIGHBOUR_MAX_DISTANCE = 1500;
    /** 医馆、学堂要到的文明等级；有学堂时新居民来时就有的熟练天数。 */
    public static final int INFIRMARY_MIN_LEVEL = 4;
    public static final int SCHOOL_MIN_LEVEL = 5;
    public static final int SCHOOL_START_DAYS = 5;
    /** 集市：每 10 人·日有一件日用品被居民买走。 */
    public static final double MARKET_GOODS_PER_PERSON_DAY = 0.1;

    /**
     * 一个居民一天里各项需求是否满足（docs/021 需求表）。
     *
     * @param housed 有带顶的床位
     * @param door 住处有门（{@code housed} 为假时不看）
     * @param water 居住区有出水的井
     * @param safe 夜间居住区有照明、有围墙
     * @param market 集市上买得到东西
     * @param choice 而且货色齐全
     */
    public record Needs(boolean fed, boolean housed, boolean salt, int foodKinds, boolean clothing, boolean pottery,
            boolean polluted, boolean attacked, boolean door, boolean water, boolean safe, boolean market, boolean choice) {
        /** 集市上只有零星几样。 */
        public Needs(boolean fed, boolean housed, boolean salt, int foodKinds, boolean clothing, boolean pottery,
                boolean polluted, boolean attacked, boolean door, boolean water, boolean safe, boolean market) {
            this(fed, housed, salt, foodKinds, clothing, pottery, polluted, attacked, door, water, safe, market, false);
        }

        /** 只给前八项：住处有门、有井，没有额外的舒适。 */
        public Needs(boolean fed, boolean housed, boolean salt, int foodKinds, boolean clothing, boolean pottery,
                boolean polluted, boolean attacked) {
            this(fed, housed, salt, foodKinds, clothing, pottery, polluted, attacked, true, true, false, false);
        }

        public static Needs comfortable() {
            return new Needs(true, true, true, 1, false, false, false, false);
        }
    }

    /**
     * 满意度 0～100。基准 60；断粮 −20（表里只写了"断粮 3 日离开"，这里另加当日的不满）；
     * 没有住所 −30（有床有顶没有门 −10）；等级 ≥ 2 没有水井 −10、夜间有照明和围墙 +5；集市买得到东西 +5，货色齐全再 +5；等级 ≥ 2 缺盐 −10；食物 ≥ 3 种 +10；等级 ≥ 2 有衣物、陶器各 +5；污染 −20；被袭击 −15。
     */
    public static int satisfaction(int civLevel, Needs needs, int moralePenalty) {
        int value = BASE_SATISFACTION;
        if (!needs.fed()) value -= 20;
        if (!needs.housed()) value -= 30;
        else if (!needs.door()) value -= DOORLESS_PENALTY;
        if (civLevel >= WELL_MIN_LEVEL && !needs.water()) value -= NO_WELL_PENALTY;
        if (civLevel >= COMFORT_MIN_LEVEL && needs.safe()) value += SAFE_BONUS;
        if (needs.market()) value += needs.choice() ? MARKET_BONUS + CHOICE_BONUS : MARKET_BONUS;
        if (civLevel >= SALT_MIN_LEVEL && !needs.salt()) value -= 10;
        if (needs.foodKinds() >= 3) value += 10;
        if (civLevel >= COMFORT_MIN_LEVEL && needs.clothing()) value += 5;
        if (civLevel >= COMFORT_MIN_LEVEL && needs.pottery()) value += 5;
        if (needs.polluted()) value -= 20;
        if (needs.attacked()) value -= 15;
        return clamp(value - Math.max(0, moralePenalty));
    }

    /** 满意度决定的工作效率：0 → 50%，100 → 120%，线性。 */
    public static double efficiency(int satisfaction) {
        return 0.5 + 0.7 * clamp(satisfaction) / 100.0;
    }

    /** 熟练度 0～1，随工作日数线性上升。 */
    public static double skill(int workDays) {
        return Math.min(1.0, Math.max(0, workDays) / (double) SKILL_FULL_DAYS);
    }

    /** 操作速度是玩家的 60%～100%：满意度和熟练度各占一半。 */
    public static double operationSpeed(int satisfaction, int workDays) {
        return 0.6 + 0.4 * (clamp(satisfaction) / 100.0 + skill(workDays)) / 2;
    }

    /** 等级 ≥ 5 要发货币工资；不发则效率 −50%。 */
    public static double wageFactor(int civLevel, boolean paid) {
        return civLevel >= WAGE_MIN_LEVEL && !paid ? 0.5 : 1.0;
    }

    /** 相对玩家的总产出率 = 效率 × 操作速度 × 工资系数。 */
    public static double output(int satisfaction, int workDays, int civLevel, boolean paid) {
        return efficiency(satisfaction) * operationSpeed(satisfaction, workDays) * wageFactor(civLevel, paid);
    }

    /** 玩家做一次要 playerTicks 刻的动作，这个工人要多少刻。 */
    public static int actionTicks(int playerTicks, int satisfaction, int workDays, int civLevel, boolean paid) {
        return (int) Math.ceil(playerTicks / output(satisfaction, workDays, civLevel, paid));
    }

    /** 断粮 3 日，或满意度低于 20 持续 5 日，离开。 */
    public static boolean leaves(int hungryDays, int unhappyDays) {
        return hungryDays >= STARVE_DAYS || unhappyDays >= UNHAPPY_DAYS;
    }

    /** 仓库里的饱食度点数折合多少人·日的口粮。 */
    public static double rationDays(int nutrition) {
        return nutrition / (double) RATION_NUTRITION;
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }

    private SettlerRules() {}
}
