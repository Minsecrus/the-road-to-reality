package com.trtr.chem;

import java.util.ArrayList;
import java.util.List;

/**
 * 反应发生的记录口（docs/035 第 4 节补：笔记本原来只记陶窑、坩埚、柴堆三处）。纯 Java，不依赖 Minecraft。
 *
 * <p>设备步进的公共基类在走自己的一秒前调 {@link #collect}：这一步里每个真的发生了的 {@link Reaction#solve}
 * （以及规则类里绕过 solve 的工艺用 {@link #record} 自报的）都被攒下来，由调用方交给记录器
 * （knowledge 模块：给设备旁的玩家记进笔记本）。没有开着的采集时 {@link #record} 什么也不做，
 * 所以预览、查看器建目录这类"假跑"不会记。
 */
public final class ReactionLog {
    private static final ThreadLocal<ArrayList<Reaction>> BUFFER = new ThreadLocal<>();

    /** 一个反应真的发生了（extent &gt; 0）。{@link Reaction#solve} 自动调；绕过 solve 的规则自己调。 */
    public static void record(Reaction reaction) {
        ArrayList<Reaction> buffer = BUFFER.get();
        if (buffer != null && !buffer.contains(reaction)) {
            buffer.add(reaction);
        }
    }

    /** 跑一步并收集这一步里发生的反应。嵌套时内层并进外层（返回空表）。 */
    public static List<Reaction> collect(Runnable step) {
        if (BUFFER.get() != null) {
            step.run();
            return List.of();
        }
        BUFFER.set(new ArrayList<>());
        try {
            step.run();
            return List.copyOf(BUFFER.get());
        } finally {
            BUFFER.remove();
        }
    }

    private ReactionLog() {}
}
