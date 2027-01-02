package com.trtr.upkeep;

import org.jetbrains.annotations.Nullable;

/**
 * 会坏的东西，自己说该修什么（docs/018 磨损与检修）：方块实体、自己的车船都实现它。毛病只有机器自己知道——冒烟可能是缺油，可能是装紧了，
 * 也可能是歪了——所以判断只在这里，别处一概不猜。要问的人一律走 {@link Upkeep#due}。
 */
public interface Serviced {
    /** 此刻最急的一处毛病；好好的、有人正拆开着在弄的返回 null。 */
    @Nullable
    Fault due();

    /** 两处里急的那一处；一样急的，先说修得了的，都修得了、都修不了的先说 a。 */
    @Nullable
    static Fault worse(@Nullable Fault a, @Nullable Fault b) {
        if (a == null || b == null) return a == null ? b : a;
        int order = a.urgency().compareTo(b.urgency());
        return order != 0 ? order > 0 ? a : b : a.repair() == null && b.repair() != null ? b : a;
    }
}
