package com.trtr.process;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** 营养的轻量激励（docs/020）：最近 10 次进食里种类 ≥ 4 种时有加成。单吃一种没有惩罚。 */
public final class DietRules {
    public static final int HISTORY = 10;
    public static final int VARIETY = 4;
    /** 最大生命加成（半颗心为 1）。 */
    public static final double MAX_HEALTH_BONUS = 2;
    /** 每次进食后缓慢恢复的时长（刻）。 */
    public static final int REGENERATION_TICKS = 200;

    /** 记下一次进食，只留最近 HISTORY 次。返回新表，不改原表。 */
    public static List<String> eat(List<String> history, String food) {
        List<String> next = new ArrayList<>(history);
        next.add(food);
        while (next.size() > HISTORY) {
            next.remove(0);
        }
        return List.copyOf(next);
    }

    public static int kinds(List<String> history) {
        int from = Math.max(0, history.size() - HISTORY);
        return new HashSet<>(history.subList(from, history.size())).size();
    }

    public static boolean varied(List<String> history) {
        return kinds(history) >= VARIETY;
    }

    private DietRules() {}
}
