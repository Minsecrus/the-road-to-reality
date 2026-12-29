package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 铸币（docs/021 货币）：币值 = 金属含量的价值。一枚币 1 mol（十分之一锭）。
 * 币的"名义金属"是币材里含量最多的那一种；成色 = 名义金属的摩尔分数。
 * 成色不足的币被试金石验出后，除了只按名义金属的含量计价，还要再打折。
 */
public final class Coinage {
    public static final double COIN_MOL = 1.0;
    public static final int COINS_PER_CAST = 10;
    public static final double STANDARD_FINENESS = 0.9;
    public static final double DEBASED_FACTOR = 0.8;

    /** 币材 → 对应的锭（物品 id），价值按锭的十分之一每 mol。 */
    private static final Map<Substance, String> METALS = new ConcurrentHashMap<>();

    static {
        METALS.put(TRTRSubstances.COPPER, EconomyRoutes.COPPER_INGOT);
    }

    /** 扩展点：登记一种币材（如银）和它的锭。 */
    public static void registerMetal(Substance metal, String ingotItemId) {
        METALS.put(metal, ingotItemId);
    }

    public static String ingotOf(Substance metal) {
        return METALS.get(metal);
    }

    /** 名义金属：币材里含量最多的一种；一点币材都没有时返回 null。 */
    public static Substance nominal(Mixture coin) {
        Substance best = null;
        double most = 1e-9;
        for (Substance metal : METALS.keySet()) {
            double amount = coin.amountOf(metal);
            if (amount > most || (amount == most && best != null && metal.id().compareTo(best.id()) < 0)) {
                most = amount;
                best = metal;
            }
        }
        return best;
    }

    /** 成色：名义金属占全部物质的摩尔分数。 */
    public static double fineness(Mixture coin) {
        Substance metal = nominal(coin);
        double total = coin.totalMoles();
        return metal == null || total <= 0 ? 0 : coin.amountOf(metal) / total;
    }

    /**
     * 一枚币的价值。
     *
     * @param valuePerMol 每 mol 币材的价值（锭的基准价值 ÷ 10）
     * @param assayedFineness 试金石验出的成色（默认就是真实成色）
     */
    public static double value(Mixture coin, ToDoubleFunction<Substance> valuePerMol, double assayedFineness) {
        Substance metal = nominal(coin);
        if (metal == null) {
            return 0;
        }
        double content = coin.amountOf(metal) * valuePerMol.applyAsDouble(metal);
        return assayedFineness + 1e-9 >= STANDARD_FINENESS ? content : content * DEBASED_FACTOR;
    }

    private Coinage() {}
}
