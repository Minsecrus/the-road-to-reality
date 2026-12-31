package com.trtr.chem;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 不溶于水的液体（油）。
 *
 * <p>容器里仍是一份 {@link Solution}：油和别的溶质一样记在 solutes 里，体积按自身密度算，存档不用改；
 * 一种物质是不是油由这里登记，分层是算出来的。静置以后轻的浮在水上，重的（煤焦油、氯仿）沉在水下。
 * 油层里溶着的东西（酚、萘）由各工艺自己按分配规则处理，不在这里。
 *
 * <p>各模块在注册自己的物质时调 {@link #register}；能当燃料的同时给出低热值。
 */
public final class Oils {
    /** 油 → 低热值，J/mol；不当燃料的记 0。 */
    private static final Map<Substance, Double> OILS = new ConcurrentHashMap<>();

    // 液体燃料取直链烷烃作代表：汽油、煤油、柴油各是一段馏分，这里各用一种碳数居中的烃代表它。
    // 熔点、沸点、密度和标准燃烧焓（已扣水的汽化热）为手册值。
    /** 汽油段。 */
    public static final Substance OCTANE = fuel("octane", "C8H18", 216, 399, 0xf2e6b0, 0.703, 5.075e6);
    /** 煤油段：点灯、喷灯、涡轮。 */
    public static final Substance DODECANE = fuel("dodecane", "C12H26", 264, 489, 0xe8dca0, 0.749, 7.515e6);
    /** 柴油段。 */
    public static final Substance HEXADECANE = fuel("hexadecane", "C16H34", 291, 560, 0xd8b860, 0.773, 9.951e6);

    private static Substance fuel(String id, String formula, double meltK, double boilK, int colour, double density, double joules) {
        return register(TRTRSubstances.defineIfAbsent(id, formula, meltK, boilK, colour, density), joules);
    }

    public static Substance register(Substance substance) {
        return register(substance, 0);
    }

    public static Substance register(Substance substance, double joulesPerMol) {
        OILS.merge(substance, joulesPerMol, Math::max);
        return substance;
    }

    public static boolean isOil(Substance substance) {
        return OILS.containsKey(substance);
    }

    public static Set<Substance> all() {
        return Set.copyOf(OILS.keySet());
    }

    /** 溶液里的油层。 */
    public static Mixture layer(Solution solution) {
        return solution.solutes().filter(Oils::isOil);
    }

    /** 撇掉油以后剩下的水层，连同悬浮物。 */
    public static Solution aqueous(Solution solution) {
        return solution.withSolutes(solution.solutes().filter(substance -> !isOil(substance)));
    }

    /** 一份没有水的油。 */
    public static Solution of(Mixture oil) {
        return Solution.of(0, oil, oil.temperatureK());
    }

    /** 油层的体积，mB。 */
    public static double volumeMb(Mixture oil) {
        return of(oil).volumeMb();
    }

    /** 油层浮在水上还是沉在水下。 */
    public static boolean floats(Mixture oil) {
        double volume = volumeMb(oil);
        return volume <= 0 || oil.totalMass() / volume < 1;
    }

    /** 烧尽一份油放的热，J。 */
    public static double joules(Mixture oil) {
        double total = 0;
        for (var entry : oil.asMap().entrySet()) total += entry.getValue() * OILS.getOrDefault(entry.getKey(), 0.0);
        return total;
    }

    public static void bootstrap() {}

    private Oils() {}
}
