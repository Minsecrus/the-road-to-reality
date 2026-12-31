package com.trtr.process;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/**
 * 文明等级的账本（docs/021 一、六）。纯数值规则：每个范围（全服，或一支队伍）一个 0～11 的等级，只升不降，
 * 降级只能由管理员显式设置。世界内容（战利品、生物掉落）始终按全部范围里的最高等级。
 */
public final class CivLedger {
    public static final int MIN_LEVEL = 0;
    public static final int MAX_LEVEL = 11;
    /** 全服范围，也是没有队伍的玩家所属的范围。 */
    public static final String SERVER = "";
    /** 青铜里程碑要求的最低锡含量，原子百分比。 */
    public static final double BRONZE_MIN_TIN_PERCENT = 5.0;

    private final Map<String, Integer> levels = new TreeMap<>();

    public CivLedger() {}

    public CivLedger(Map<String, Integer> saved) {
        saved.forEach((scope, level) -> {
            if (clamp(level) > MIN_LEVEL) {
                levels.put(scope, clamp(level));
            }
        });
    }

    public static int clamp(int level) {
        return Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
    }

    /** 这个范围自己记下的等级。 */
    public int recorded(String scope) {
        return levels.getOrDefault(scope, MIN_LEVEL);
    }

    /** 全部范围里的最高等级：世界内容按它同步。 */
    public int worldLevel() {
        int highest = MIN_LEVEL;
        for (int level : levels.values()) {
            highest = Math.max(highest, level);
        }
        return highest;
    }

    /**
     * 对某个范围生效的等级。不分队伍时人人都是全服最高；分队伍时各队只看自己的记录。
     */
    public int level(String scope, boolean teamScoped) {
        return teamScoped ? recorded(scope) : worldLevel();
    }

    /**
     * 达成里程碑：把等级抬到至少 {@code level}。已经不低于它时什么也不变。
     *
     * @return 生效等级是否因此升高
     */
    public boolean raise(String scope, int level, boolean teamScoped) {
        int before = level(scope, teamScoped);
        int target = clamp(level);
        if (target <= before) {
            return false;
        }
        levels.put(scope, target);
        return true;
    }

    /**
     * 管理员设置：可升可降。不分队伍时降级会把所有范围压到不高于新值，否则最高值不会变。
     *
     * @return 设置前的生效等级
     */
    public int set(String scope, int level, boolean teamScoped) {
        int before = level(scope, teamScoped);
        int target = clamp(level);
        if (!teamScoped) {
            levels.replaceAll((key, value) -> Math.min(value, target));
        }
        levels.put(scope, target);
        levels.values().removeIf(value -> value <= MIN_LEVEL);
        return before;
    }

    /** 存档用：范围 → 等级，只含非零项。 */
    public Map<String, Integer> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(levels));
    }

    /** 一件含锡的铜合金铸件够不够算"青铜"里程碑。 */
    public static boolean countsAsBronze(double tinAtomPercent) {
        return tinAtomPercent >= BRONZE_MIN_TIN_PERCENT - 1e-9;
    }

    /** 等级 {@code level} 时，"直到 untilLevel 级才解禁"的东西是否仍被禁。 */
    public static boolean stillBanned(int level, int untilLevel) {
        return level < untilLevel;
    }
}
