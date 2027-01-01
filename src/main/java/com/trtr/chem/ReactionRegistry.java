package com.trtr.chem;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 反应注册表。当前为代码注册；后续切换为 JSON 数据加载（ADR-003）。
 */
public final class ReactionRegistry {

    public static final int MAX_ITERATIONS = 32;

    private final List<Reaction> reactions = new ArrayList<>();

    public ReactionRegistry register(Reaction reaction) {
        reactions.add(reaction);
        return this;
    }

    public List<Reaction> all() {
        return List.copyOf(reactions);
    }

    /** 求解到稳态：反复取优先级最高的可发生反应，直到无反应或达到迭代上限（016 求解规则 3）。 */
    public Mixture settle(Mixture mixture) {
        Mixture current = mixture;
        for (int i = 0; i < MAX_ITERATIONS; i++) {
            Optional<Reaction.Result> result = tick(current);
            if (result.isEmpty()) {
                break;
            }
            current = result.get().output();
        }
        return current;
    }

    /** 反应从哪里取热、把热放到哪里去：炉子自己就是一个。 */
    public interface HeatStore {
        double kelvin();

        /** 降到 floorK 以前拿得出多少焦耳。 */
        double above(double floorK);

        /** 料变成了 now，吸走 joules（放热是负的）；此后的温度由它重算。 */
        void react(Mixture now, double joules);
    }

    /**
     * 同 {@link #settle(Mixture)}，但吸热的反应要从 store 里取热：热只够转化一部分，就只走那么多，温度停在反应起头的那一点上；
     * 放热的反应把热还给它。石灰岩分解、矿石还原因此会把炉温拖住一阵。
     */
    public Mixture settle(Mixture mixture, HeatStore store) {
        Mixture current = mixture;
        for (int i = 0; i < MAX_ITERATIONS; i++) {
            Reaction.Result next = null;
            for (Reaction reaction : reactions) {
                if (!reaction.applicableTo(current)) continue;
                double absorbs = reaction.absorbsJoules(), spare = absorbs <= 0 ? 0 : store.above(reaction.condition().minTempK());
                if (absorbs > 0 && spare <= 1e-6) continue; // as hot as it has to be, but no heat to go on with
                Reaction.Result full = reaction.solve(current);
                if (!full.occurred()) continue;
                double wanted = absorbs * full.extent();
                next = wanted <= spare || absorbs <= 0 ? full : full.partial(current, spare / wanted);
                store.react(next.output(), absorbs * next.extent());
                break;
            }
            if (next == null) break;
            current = next.output().atTemperature(store.kelvin());
        }
        return current;
    }

    /** 找到第一个可发生的反应并求解（确定性：注册顺序即优先级）。 */
    public Optional<Reaction.Result> tick(Mixture mixture) {
        for (Reaction reaction : reactions) {
            if (reaction.applicableTo(mixture)) {
                Reaction.Result result = reaction.solve(mixture);
                if (result.occurred()) {
                    return Optional.of(result);
                }
            }
        }
        return Optional.empty();
    }
}
