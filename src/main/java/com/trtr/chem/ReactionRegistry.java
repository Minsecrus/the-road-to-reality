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
