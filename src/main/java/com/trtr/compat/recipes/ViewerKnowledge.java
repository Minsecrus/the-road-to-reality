package com.trtr.compat.recipes;

import java.util.Map;

/**
 * 客户端一侧记着的"本机玩家的笔记本里有哪些反应"。笔记本平时不同步到客户端，而 JEI、EMI 在客户端筛选条目，
 * 所以服务端把这一小份摘要单独发过来（{@code compat.ViewerKnowledgeSync}）。不引用任何客户端类。
 */
public final class ViewerKnowledge {
    /** 反应 id → 方程式是否可以显示。 */
    private static volatile Map<String, Boolean> reactions = Map.of();

    public static void receive(Map<String, Boolean> known) {
        reactions = Map.copyOf(known);
        InfoGate.changed();
    }

    public static boolean knows(String reactionId) {
        return reactions.containsKey(reactionId);
    }

    public static boolean equationVisible(String reactionId) {
        return Boolean.TRUE.equals(reactions.get(reactionId));
    }

    public static int size() {
        return reactions.size();
    }

    private ViewerKnowledge() {}
}
