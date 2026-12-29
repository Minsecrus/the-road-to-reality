package com.trtr.chem;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 给脚本和数据用的入口（docs/023 三）：用字符串 id 和数值定义物质、反应、混合物。
 * 纯 Java；KubeJS 接入（com.trtr.compat.kubejs）只是把脚本调用转到这里。
 * 反应必须配平，否则拒绝登记——脚本写错不能让物质凭空出现。
 */
public final class ScriptChemistry {
    private static final List<Reaction> REACTIONS = new CopyOnWriteArrayList<>();

    /** 去掉可选的 trtr: 前缀。 */
    public static String key(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("empty substance id");
        String trimmed = id.trim();
        return trimmed.startsWith("trtr:") ? trimmed.substring(5) : trimmed;
    }

    /** 定义物质；该 id 已存在时返回已有的。熔点、沸点、密度未知传 NaN。 */
    public static Substance substance(String id, String formula, double meltK, double boilK, int color, double density) {
        return TRTRSubstances.defineIfAbsent(key(id), formula, meltK, boilK, color, density);
    }

    public static Substance require(String id) {
        Substance substance = TRTRSubstances.byId(key(id));
        if (substance == null) throw new IllegalArgumentException("unknown substance: " + id);
        return substance;
    }

    /**
     * 定义并登记一条反应。系数必须是正整数，两边原子数必须相等。
     *
     * @param catalyst 催化剂 id，没有传 null
     */
    public static Reaction reaction(String id, Map<String, ? extends Number> reactants, Map<String, ? extends Number> products,
            double minTempK, double maxTempK, String catalyst) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("empty reaction id");
        for (Reaction existing : REACTIONS) {
            if (existing.id().equals(id)) throw new IllegalArgumentException("duplicate reaction id: " + id);
        }
        Reaction.Builder builder = Reaction.of(id);
        Map<Element, Integer> balance = new EnumMap<>(Element.class);
        if (reactants != null) {
            reactants.forEach((name, n) -> {
                Substance substance = require(name);
                int coefficient = coefficient(id, name, n);
                builder.reactant(substance, coefficient);
                substance.formula().atoms().forEach((element, count) -> balance.merge(element, count * coefficient, Integer::sum));
            });
        }
        if (products != null) {
            products.forEach((name, n) -> {
                Substance substance = require(name);
                int coefficient = coefficient(id, name, n);
                builder.product(substance, coefficient);
                substance.formula().atoms().forEach((element, count) -> balance.merge(element, -count * coefficient, Integer::sum));
            });
        }
        balance.values().removeIf(count -> count == 0);
        if (!balance.isEmpty()) {
            throw new IllegalArgumentException("reaction " + id + " is not balanced, excess on the left: " + balance);
        }
        double max = Double.isNaN(maxTempK) || maxTempK <= 0 ? Double.MAX_VALUE : maxTempK;
        builder.condition(new Reaction.Condition(Double.isNaN(minTempK) ? 0 : minTempK, max,
                catalyst == null || catalyst.isBlank() ? null : require(catalyst)));
        Reaction reaction = builder.build();
        REACTIONS.add(reaction);
        return reaction;
    }

    private static int coefficient(String reaction, String substance, Number value) {
        double number = value == null ? 0 : value.doubleValue();
        if (number < 1 || number != Math.rint(number)) {
            throw new IllegalArgumentException("reaction " + reaction + ": coefficient of " + substance + " must be a positive integer");
        }
        return (int) number;
    }

    /** 室温下的混合物，量为 mol。 */
    public static Mixture mixture(Map<String, ? extends Number> amounts) {
        Mixture[] mixture = {Mixture.empty(Heat.AMBIENT_K)};
        amounts.forEach((name, mol) -> mixture[0] = mixture[0].plus(require(name), mol.doubleValue()));
        return mixture[0];
    }

    /** 脚本登记过的全部反应，按登记顺序。 */
    public static List<Reaction> reactions() {
        return List.copyOf(REACTIONS);
    }

    /** 在已有反应表后面接上若干条反应（已有的优先）。 */
    public static ReactionRegistry appended(ReactionRegistry base, List<Reaction> extra) {
        ReactionRegistry registry = new ReactionRegistry();
        base.all().forEach(registry::register);
        extra.forEach(registry::register);
        return registry;
    }

    private ScriptChemistry() {}
}
