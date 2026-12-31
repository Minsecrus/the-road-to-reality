package com.trtr.process;

/**
 * 药的规则（docs/050）：发酵罐一炉的料与火候、一剂药管多久、医馆一晚上治好几天。
 * 纯数值，不依赖 Minecraft；接线在 com.trtr.pharma。
 *
 * <p>时间一律按"游戏里的一天 = 二十分钟"折算真实的小时：真实 1 h = 50 s（{@link #SECONDS_PER_HOUR}）。
 */
public final class MedicineRules {
    /** 真实的一小时折成几秒：一天 24 h = 1200 s。 */
    public static final double SECONDS_PER_HOUR = 1200.0 / 24;

    // ---- 发酵罐（深层发酵，1942 年皮奥里亚）

    /** 一炉的培养液，mB。 */
    public static final int BROTH_MB = 2000;
    /** 一炉要几份料（面粉一类的淀粉料）、几份硫酸铵。 */
    public static final int FEED_PER_BATCH = 8;
    public static final int NUTRIENT_SALT_PER_BATCH = 1;
    /**
     * 一份面粉折多少 mol 淀粉：一份约合 100 g 面粉，面粉约七成半是淀粉，
     * 按葡萄糖残基（162 g/mol）算是 0.46 mol，取 0.5。硫酸铵按物品自带的成分算，不另定。
     */
    public static final double STARCH_MOL_PER_FEED = 0.5;
    /**
     * 糖的碳有多少成最后变成药。1945 年前后的发酵液约 1000 单位/mL（0.6 g/L 青霉素），
     * 底物乳糖约 30 g/L，即百分之二；其余的糖都被霉自己烧掉了。
     */
    public static final double PENICILLIN_SHARE = 0.02;

    /** 灭菌：下面生火把料液烧到这个温度，保这么多秒（真实是 121 ℃ 蒸汽 20 min；这里按常压沸水记）。 */
    public static final double STERILISE_K = 373;
    public static final int STERILISE_SECONDS = 60;
    /** 撤火之后每秒降几度；旁边有冷库快几倍。 */
    public static final double COOL_K_PER_SECOND = 1.0;
    public static final double COLD_STORE_FACTOR = 3;
    /** 冷到这个温度才能接种：再热一点霉就烫死了。 */
    public static final double SEED_K = 303;
    /** 长菌的温度窗口（真实 24～25 ℃，这里给一档余量）。 */
    public static final double GROW_K = 297;
    public static final double GROW_MAX_K = 303;
    /** 一炉长多久（为玩法选的；真实的深层发酵要四到五天）。冷库边上这么多秒，只有水套的慢一倍。 */
    public static final int GROW_SECONDS = 240;
    public static final int WATER_JACKET_FACTOR = 2;
    /** 代谢放的热：没有冷源时每秒升几度。 */
    public static final double METABOLIC_K_PER_SECOND = 0.2;
    /** 没有冷源撑过这么多秒，一炉就坏了（霉烧死，长出来的也水解掉）。 */
    public static final int SPOIL_SECONDS = 30;
    /** 找冷库找多远（格）。 */
    public static final int COLD_RANGE = 2;

    /** 一炉长出多少 mol 青霉素。 */
    public static double penicillinMol(double starchMol) {
        return Math.max(0, starchMol) * PENICILLIN_SHARE * 2 / 8;
    }

    /** 一炉要长几秒：冷库 1 倍，只有水套 2 倍。 */
    public static int growSeconds(boolean coldStore) {
        return coldStore ? GROW_SECONDS : GROW_SECONDS * WATER_JACKET_FACTOR;
    }

    /** 没有冷源的这些秒里，罐里的温度。 */
    public static double warmedK(int warmSeconds) {
        return Math.min(GROW_MAX_K + 10, GROW_K + METABOLIC_K_PER_SECOND * Math.max(0, warmSeconds));
    }

    // ---- 一剂药管多久（真实的半衰期与给药间隔，折成游戏秒）

    /** 阿司匹林：一剂管四小时。 */
    public static final int ASPIRIN_SECONDS = (int) (4 * SECONDS_PER_HOUR);
    /** 磺胺：一天四次，一剂管六小时。 */
    public static final int SULFANILAMIDE_SECONDS = (int) (6 * SECONDS_PER_HOUR);
    /** 青霉素 G：排得极快，当年每三小时打一针。 */
    public static final int PENICILLIN_SECONDS = (int) (3 * SECONDS_PER_HOUR);

    /** 空腹吃阿司匹林会烧胃：饱食度低于这个数就闹肚子。 */
    public static final int EMPTY_STOMACH = 6;
    /** 阿司匹林闹肚子多少秒。 */
    public static final int GASTRIC_SECONDS = 15;
    /** 磺胺、青霉素把伤口养好的秒数。 */
    public static final int SULFANILAMIDE_MEND_SECONDS = 20;
    public static final int PENICILLIN_MEND_SECONDS = 20;
    /** 青霉素只对快撑不住的人用得上：血量低于这个比例。 */
    public static final double PENICILLIN_WOUNDED = 0.5;

    // ---- 医馆（settler.SettlerEntity 过夜时结算）

    /** 一包磺胺让病人少躺一天。 */
    public static final int SULFANILAMIDE_DAYS = 1;
    /** 还要躺这么多天以上，才值得用一支青霉素；用了就全好。 */
    public static final int PENICILLIN_MIN_DAYS = 2;

    /** 医馆这一晚用药之后，还剩几天停工。negative 的药量当作没有。 */
    public static int afterTreatment(int offWorkDays, boolean sulfanilamide, boolean penicillin) {
        if (offWorkDays <= 0) return 0;
        if (penicillin && offWorkDays >= PENICILLIN_MIN_DAYS) return 0;
        return sulfanilamide ? Math.max(0, offWorkDays - SULFANILAMIDE_DAYS) : offWorkDays;
    }

    private MedicineRules() {}
}
