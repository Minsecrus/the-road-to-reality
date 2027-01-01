package com.trtr.process;

/**
 * 一份种子的品种：比寻常的种子耐盐、耐寒、早熟、多产各强几档。寻常的全是 0。
 *
 * <p>人没有造出这些性状，只是留种（docs/020 选种）。田里每一茬都有几株长得和邻居不一样；在咸地、冷地上，
 * 还绿着的那一株就是要找的。收下来的种子带着它的性状，单独留、单独种，下一茬整片都是它。
 */
public record Strain(int salt, int cold, int early, int yield) {
    public static final Strain COMMON = new Strain(0, 0, 0, 0);

    public enum Trait { SALT, COLD, EARLY, YIELD }

    /** 一茬里有多少株碰巧强出一档：五十株里一株（为玩而定，真实的田里几千株挑一株）；越往上越难得。 */
    private static final double SPORT = 0.02;
    /** 每一档多耐多少盐，dS/m：大麦、小麦的地方品种之间差到三四个单位。 */
    public static final double SALT_PER_STEP = 1.5;
    /** 每一档把起始生长的温度压低多少，K。 */
    public static final double COLD_K_PER_STEP = 1.5;
    /** 每一档长得快多少。早熟的穗子小一点。 */
    public static final double EARLY_PER_STEP = 0.12;
    private static final double EARLY_COSTS = 0.04;
    /** 每一档多结多少：地里的肥够才多得出来，多结的那些也要从地里拿。 */
    private static final double YIELD_PER_STEP = 0.08;

    public boolean common() {
        return equals(COMMON);
    }

    public int of(Trait trait) {
        return switch (trait) {
            case SALT -> salt;
            case COLD -> cold;
            case EARLY -> early;
            case YIELD -> yield;
        };
    }

    public Strain better(Trait trait) {
        return new Strain(salt + (trait == Trait.SALT ? 1 : 0), cold + (trait == Trait.COLD ? 1 : 0),
                early + (trait == Trait.EARLY ? 1 : 0), yield + (trait == Trait.YIELD ? 1 : 0));
    }

    /** 种下这一粒，长出来的是什么：多半和它一样，偶尔有一株强出一档。roll、pick 各是 0～1 的运气。 */
    public Strain sprout(double roll, double pick) {
        Trait trait = Trait.values()[(int) Math.min(3, pick * 4)];
        return roll < SPORT / ((1 + of(trait)) * (1 + of(trait))) ? better(trait) : this;
    }

    /** 结实的倍数。 */
    public double bears() {
        return (1 + YIELD_PER_STEP * yield) * Math.max(0.5, 1 - EARLY_COSTS * early);
    }

    /** 长得多快，倍数。 */
    public double hurries() {
        return 1 + EARLY_PER_STEP * early;
    }

    /** 存盘用的短写，寻常的是空串。 */
    public String code() {
        return common() ? "" : salt + "." + cold + "." + early + "." + yield;
    }

    public static Strain parse(String code) {
        String[] parts = code.split("\\.");
        if (parts.length != 4) return COMMON;
        try {
            return new Strain(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]), Integer.parseInt(parts[3]));
        } catch (NumberFormatException broken) {
            return COMMON;
        }
    }
}
