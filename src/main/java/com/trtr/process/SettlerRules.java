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

    /** 一个居民一天里各项需求是否满足（docs/021 需求表）。 */
    public record Needs(boolean fed, boolean housed, boolean salt, int foodKinds, boolean clothing, boolean pottery,
            boolean polluted, boolean attacked) {
        public static Needs comfortable() {
            return new Needs(true, true, true, 1, false, false, false, false);
        }
    }

    /**
     * 满意度 0～100。基准 60；断粮 −20（表里只写了"断粮 3 日离开"，这里另加当日的不满）；
     * 没有住所 −30；等级 ≥ 2 缺盐 −10；食物 ≥ 3 种 +10；等级 ≥ 2 有衣物、陶器各 +5；污染 −20；被袭击 −15。
     */
    public static int satisfaction(int civLevel, Needs needs, int moralePenalty) {
        int value = BASE_SATISFACTION;
        if (!needs.fed()) value -= 20;
        if (!needs.housed()) value -= 30;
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
