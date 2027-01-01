package com.trtr.process;

/**
 * 林子长多快（docs/020 林木）。纯规则。树有自己的钟，比土地的快十倍：年数照真的树种，几年算一天是为玩定的。
 *
 * <p>树苗长成一棵看得见的树要好些年，所以天然林里的老树砍一棵少一棵。阔叶树砍了根还活着，树桩上冒出一丛新枝，
 * 几年就能再砍，这就是矮林作业（coppice）：欧洲、中国的薪炭林几千年都这样经营。针叶树砍了不发，要重新栽。
 */
public final class Forestry {
    /**
     * 树的一年多少刻。照土地的钟（一季当一年）橡树要长四十个游戏日，种下的树苗谁也等不到；庄稼从几个月压到一两天，
     * 树也再压短十倍，橡树四天，云杉六天。树种之间谁快谁慢、树桩几年发成什么，比例不动。
     */
    public static final double YEAR_TICKS = SoilRules.SEASON_DAYS * 24000.0 / 10;

    /**
     * 一棵树苗长到原版那么大一棵树要几年：高五到八米、干粗二三十厘米。桦、相思树这些先锋树种快，云杉慢，
     * 四棵一起长的大黑橡、大云杉要几十年（各树种的生长表，取中等立地）。
     */
    public static double saplingYears(String species) {
        return switch (species) {
            case "birch", "acacia", "jungle" -> 8;
            case "spruce" -> 15;
            case "dark_oak" -> 30;
            default -> 10;
        };
    }

    /** 四棵一起长成一棵大树（大云杉、大丛林木、黑橡）要几年。 */
    public static final double GIANT_YEARS = 40;

    /** 砍过的树桩上的新枝长到几年。阶段：刚砍、条子、棍子、椽子；到了 {@link #REGROWN_YEARS} 又是一棵树。 */
    public static final double[] SHOOT_YEARS = {0, 1, 3, 7};
    /** 树桩上的萌条十来年又长成一棵树（不再砍的矮林叫“超龄萌生林”）。 */
    public static final double REGROWN_YEARS = 12;

    /** 砍下这么多年的萌条是哪一阶段：0 刚砍，1 一年生的条子，2 三年的棍子，3 七年的椽子。 */
    public static int shootStage(double years) {
        int stage = 0;
        for (int i = 1; i < SHOOT_YEARS.length; i++) if (years >= SHOOT_YEARS[i]) stage = i;
        return stage;
    }

    /**
     * 一丛萌条砍下来是什么，件数。条子是编筐、编篱笆的柳条；棍子和椽子劈柴、烧炭；七年的栎树条子剥得下鞣革的树皮
     * （栎树矮林十五到二十五年一伐，春天剥皮卖给鞣坊）。越往后一年长得越多，所以轮伐期越长，每年平均得的木头越多，
     * 只是要等。
     *
     * @return {柳条, 木棍, 木柴, 树皮}
     */
    public static int[] shootHarvest(int stage, boolean tanbark) {
        return switch (stage) {
            case 1 -> new int[] {3, 0, 0, 0};
            case 2 -> new int[] {1, 4, 2, 0};
            case 3 -> new int[] {0, 2, 8, tanbark ? 2 : 0};
            default -> new int[] {0, 0, 0, 0};
        };
    }

    /** 挖掉一个树桩得几件柴。 */
    public static final int GRUBBED_FIREWOOD = 2;

    private Forestry() {}
}
