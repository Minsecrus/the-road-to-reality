package com.trtr.compat.recipes;

import java.util.function.DoublePredicate;

/** 用游戏规则本身找转变温度：不抄"某物多少度烧成"，而是问规则"这个温度行不行"。纯 Java。 */
public final class Thresholds {
    /**
     * happens 从 false 变成 true 的最低温度，取整到 1 K。假定在 [from, to] 上只变一次。
     * 整个范围都是 false 返回 NaN；from 处已经是 true 返回 from。
     */
    public static double lowest(DoublePredicate happens, double from, double to) {
        if (!happens.test(to)) {
            return Double.NaN;
        }
        if (happens.test(from)) {
            return from;
        }
        double low = from;
        double high = to;
        while (high - low > 1) {
            double middle = Math.floor((low + high) / 2);
            if (happens.test(middle)) {
                high = middle;
            } else {
                low = middle;
            }
        }
        return high;
    }

    private Thresholds() {}
}
