package com.trtr.chem;

import java.util.List;

/**
 * 油脂与皂（docs/020「纤维与油脂」「制皂」）。油脂就是甘油三酯，所以一件牛油有多重、烧起来放多少热、
 * 抹得开多少毫升、能皂化出多少皂，全由这一份成分算出来，不另写一张重量表，也不另写一条出油率。
 *
 * <p>真实的脂肪是几十种甘油三酯的混合，这里各取含量最高的那一种作代表记账，和液体燃料取直链烷烃代表一段馏分是同一个做法：
 * 牛羊脂取三硬脂酸甘油酯（硬脂酸、棕榈酸为主，所以常温是硬的），猪脂取三棕榈酸甘油酯（熔点低些，所以猪油软），
 * 菜籽、亚麻、芝麻油取三油酸甘油酯（不饱和，五度就化开，所以常温是液体）。三样的发热量都在 37 MJ/kg 上下，
 * 和食物里脂肪每克九千卡是同一个数，所以点灯烧掉的和吃下去的是同一本账。
 *
 * <p>熔点、密度为手册值；燃烧热取手册的弹式热量计值（约 39.6 MJ/kg）减去生成水的汽化热，得低热值。
 */
public final class Fats {
    private static final double NA = Double.NaN;

    // ---- 甘油三酯（都按 Oils 登记：不溶于水，静置浮在水上）

    /** 三硬脂酸甘油酯 C57H110O6：牛脂、羊脂的代表，72 ℃ 才化，所以牛油切得成块。 */
    public static final Substance TRISTEARIN = Oils.register(s("tristearin", "C57H110O6", 345, NA, 0xf4efdc, 0.862), 32.68e6);
    /** 三棕榈酸甘油酯 C51H98O6：猪脂的代表，66 ℃ 化，比牛油软。 */
    public static final Substance TRIPALMITIN = Oils.register(s("tripalmitin", "C51H98O6", 339, NA, 0xf6f1e4, 0.882), 29.74e6);
    /** 三油酸甘油酯 C57H104O6：菜籽、亚麻、芝麻油的代表，五度就是液体。 */
    public static final Substance TRIOLEIN = Oils.register(s("triolein", "C57H104O6", 278, NA, 0xe8d98a, 0.907), 32.77e6);

    /** 甘油 C3H8O3：皂化的另一半产物，和水混溶，所以留在废液里，不跟着皂走。 */
    public static final Substance GLYCEROL = s("glycerol", "C3H8O3", 291, 563, 0xf2f2ea, 1.261);

    // ---- 皂（脂肪酸盐）：一种油脂配一种脂肪酸，所以三种油脂各有各的皂，重量一两不差

    /** 硬脂酸钠：牛羊脂加烧碱做的硬皂，冷水里几乎不溶，所以成得了块、盐析得出来。 */
    public static final Substance SODIUM_STEARATE = s("sodium_stearate", "C18H35NaO2", 518, NA, 0xf0ece0, 1.02);
    /** 棕榈酸钠：猪脂加烧碱。 */
    public static final Substance SODIUM_PALMITATE = s("sodium_palmitate", "C16H31NaO2", 543, NA, 0xf2eee2, 1.06);
    /** 油酸钠：植物油加烧碱，比前两种软。 */
    public static final Substance SODIUM_OLEATE = s("sodium_oleate", "C18H33NaO2", 505, NA, 0xf0ead6, 1.10);
    /** 硬脂酸钾：钾碱（草木灰）做的软皂，溶得多，所以是一缸糊，装桶不成块。 */
    public static final Substance POTASSIUM_STEARATE = s("potassium_stearate", "C18H35KO2", 478, NA, 0xeee8d4, 1.03);
    public static final Substance POTASSIUM_PALMITATE = s("potassium_palmitate", "C16H31KO2", 462, NA, 0xf0ecdc, 1.07);
    public static final Substance POTASSIUM_OLEATE = s("potassium_oleate", "C18H33KO2", 506, NA, 0xeee6d0, 1.09);

    private static Substance s(String id, String formula, double meltK, double boilK, int colour, double density) {
        return TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, colour, density);
    }

    // ---- 一件油脂有多少

    /**
     * 一件油脂里的甘油三酯，mol。取 0.25 mol：牛油合 223 g、240 mL，正是一块板油、一盅油的分量，
     * 也正好够抹一副轴承（250 mL）、点一盏灯一整天。
     */
    public static final double ITEM_MOL = 0.25;
    /** 一件生脂里的水，mol：板油八成半是脂，其余是水和筋膜，熬的时候走掉，所以熬出来的比下锅的轻。 */
    public static final double RAW_WATER_MOL = 2;
    /**
     * 一盏扁灯芯的油灯烧多少功率的油，W。真实的单芯油灯每小时烧九克上下的油，合 94 W；
     * 所以一件牛油（8.2 MJ）点得亮二十四个钟头，正好是世界里的一天。
     */
    public static final double LAMP_WATTS = 94;
    /** 榨油的籽含油几成（手册值）：亚麻籽四成、菜籽四成二、芝麻五成，取中间的四成四。 */
    public static final double SEED_OIL_SHARE = 0.44;

    /** 一份油在灯里烧多少小时。 */
    public static double lampHours(Mixture oil) {
        return Oils.joules(oil) / LAMP_WATTS / 3600;
    }

    /** 这样东西是甘油三酯（能皂化、能吃、能点灯的那种油）。 */
    public static boolean triglyceride(Substance substance) {
        return substance.equals(TRISTEARIN) || substance.equals(TRIPALMITIN) || substance.equals(TRIOLEIN);
    }

    /** 皂：钠皂硬，钾皂软。 */
    public static final List<Substance> HARD_SOAPS = List.of(SODIUM_STEARATE, SODIUM_PALMITATE, SODIUM_OLEATE);
    public static final List<Substance> SOFT_SOAPS = List.of(POTASSIUM_STEARATE, POTASSIUM_PALMITATE, POTASSIUM_OLEATE);

    /** 这样东西是皂。 */
    public static boolean soap(Substance substance) {
        return HARD_SOAPS.contains(substance) || SOFT_SOAPS.contains(substance);
    }

    /** 一份料里的皂。 */
    public static Mixture soapIn(Mixture mixture) {
        return mixture.filter(Fats::soap);
    }

    /** 一份料里的油脂。 */
    public static Mixture in(Mixture mixture) {
        return mixture.filter(Fats::triglyceride);
    }

    /**
     * 这份油算不算矿物油（接口，给「力」那一套：{@link com.trtr.process.Oiling.State#mineral}）。
     * 矿物油撑得开油膜，牛油、植物油只抹住表面，所以同样一副轴承上矿物油省一半的力——差别在成分，不在物品是哪一件。
     * 油脂占多数的是油脂，其余（石油馏分、润滑油）按矿物油算；什么油都没有的按油脂算，和从前抹一团牛油一样。
     */
    public static boolean mineral(Mixture oil) {
        double fat = in(oil).totalMass(), all = oil.filter(Oils::isOil).totalMass();
        return all > 0 && fat < all / 2;
    }

    /** 一份料里的油有多少毫升（接口，同上）：体积由成分和各自的密度算，一件油脂抹得开多少就是它有多少。 */
    public static double millilitres(Mixture oil) {
        Mixture oils = oil.filter(Oils::isOil);
        return oils.isEmpty() ? 0 : Oils.volumeMb(oils);
    }

    public static List<Substance> all() {
        return List.of(TRISTEARIN, TRIPALMITIN, TRIOLEIN, GLYCEROL, SODIUM_STEARATE, SODIUM_PALMITATE, SODIUM_OLEATE,
                POTASSIUM_STEARATE, POTASSIUM_PALMITATE, POTASSIUM_OLEATE);
    }

    /*
     * 溶解度（g/100 g 水，冷/热，手册值的量级）。皂热水里化得开、凉了结成冻，这是皂要趁热打、凉了才成块的来历；
     * 钾皂比钠皂溶得多，所以草木灰只做得出软皂，装不成块。同一族三种皂的溶解度差得不多，取一个数。
     * 写在静态块里而不是 bootstrap 里：皂化是纯规则，单元测试里也要算得对，不能等模块登记。
     */
    static {
        Solubility.register(GLYCEROL, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
        for (Substance soap : HARD_SOAPS) Solubility.register(soap, 1, 25);
        for (Substance soap : SOFT_SOAPS) Solubility.register(soap, 5, 60);
    }

    /** 模块 init 时调一次，确保这些物质登记进了 {@link TRTRSubstances}。 */
    public static void bootstrap() {}

    private Fats() {}
}
