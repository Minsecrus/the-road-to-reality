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
    /** 撤火之后罐壁自己散多少热；罐身的夹套里走凉水、走冷盐水（挨着河、池、冷却塔、冷库）时另外带走多少，W/K。 */
    public static final double SHELL_W_PER_K = 60, JACKET_W_PER_K = 400;
    /** 冷到这个温度才能接种：再热一点霉就烫死了。 */
    public static final double SEED_K = 303;
    /** 长菌的温度窗口（真实 24～25 ℃，这里给一档余量）。 */
    public static final double GROW_K = 297;
    public static final double GROW_MAX_K = 303;
    /** 一炉长多久（为玩法选的；真实的深层发酵要四到五天）。 */
    public static final int GROW_SECONDS = 240;
    /** 只有水套的罐子，罐里比冷库边上热这么多度：夏天的河水凉不到二十四度。 */
    public static final double WATER_JACKET_K = 301;
    /** 代谢放的热：没有冷源时每秒升几度（旧值，供参考）。 */
    public static final double METABOLIC_K_PER_SECOND = 0.2;
    /** 代谢放热功率，W：淀粉呼吸放热折算到压缩后的炉期；无冷源时壳体散热压不住，罐温升破霉菌上限。 */
    public static final double METABOLIC_WATTS = 2400;
    /** 冷库夹套的冷盐水温度，K：加上代谢放热后罐内正好稳在 297 K 上下。 */
    public static final double COLD_JACKET_K = 291;
    /** 找冷库找多远（格）。 */
    public static final int COLD_RANGE = 2;

    /**
     * 霉在最适温度下每小时长几倍（自然对数）。真实的产黄青霉四五个钟头才翻一倍，一炉要四五天；
     * 这个数是压过的，为的是一炉仍旧是原来那 {@link #GROW_SECONDS} 秒——压缩是早先为玩法定的，没有改。
     * 压的只是快慢，形状（温度怎么影响、和杂菌怎么赛跑）是真的。
     */
    public static final double MOULD_PER_HOUR = 2;

    /**
     * 罐里的霉按和酒、奶酪、腌菜同一条生长律长（{@link Culture}，Rosso 的基数温度模型）。
     * 这不是新菌种，是把从前"长够 {@link #GROW_SECONDS} 秒就成"换成同一条规律：
     * 三个基数温度就是原来写在这里的那几个数（四度起长、二十四五度最适、三十二度以上不长，
     * 都是产黄青霉的常见值）。于是"要冷"不再靠一个单独的计时器：罐一热，杂菌（最适是人的体温）长得比霉快，
     * 先占满罐子，这一炉就废了——和一缸酒变成醋是同一件事。
     */
    public static final Culture.Germ MOULD = new Culture.Germ(277, GROW_K, GROW_MAX_K + 2, MOULD_PER_HOUR);

    /** 长满了以后再出多少小时的药。和长速一样，是压过的。 */
    public static final double BATCH_HOURS = 2;

    /** 一罐培养液：霉没有盐、没有酒精压杂菌，靠的是灭菌、滤筒和低温，所以罐一热就输。 */
    public static final Culture.Kind BROTH = new Culture.Kind(MOULD, BATCH_HOURS, 1, 1);

    /** 一炉长出多少 mol 青霉素。 */
    public static double penicillinMol(double starchMol) {
        return Math.max(0, starchMol) * PENICILLIN_SHARE * 2 / 8;
    }

    /** 有冷源时罐里是多少度：冷库压得到最适，只有水套的压不到，霉慢、杂菌快。 */
    public static double cooledK(boolean coldStore) {
        return coldStore ? GROW_K : WATER_JACKET_K;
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
