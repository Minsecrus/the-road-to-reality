package com.trtr.process;

import java.util.List;
import java.util.Locale;

/** 地图标记的种类（docs/022 笔记本"矿点"）：矿点、聚落、炉窑。纯数据，地图模组的接入按它取颜色和符号。 */
public final class SiteKinds {
    public static final String ORE_SITE = "ore_site";
    public static final String SETTLEMENT = "settlement";
    public static final String FURNACE = "furnace";
    /** 不认识的种类一律归到这里，不丢标记。 */
    public static final String OTHER = "site";

    public static final List<String> ALL = List.of(ORE_SITE, SETTLEMENT, FURNACE);

    /** 规范化：去空白、小写、去掉 trtr: 前缀；不认识的返回 {@link #OTHER}。 */
    public static String normalize(String kind) {
        if (kind == null) return OTHER;
        String key = kind.trim().toLowerCase(Locale.ROOT);
        if (key.startsWith("trtr:")) key = key.substring(5);
        return ALL.contains(key) ? key : OTHER;
    }

    /** 标记颜色，0xRRGGBB。 */
    public static int color(String kind) {
        return switch (normalize(kind)) {
            case ORE_SITE -> 0x2F9E6E;
            case SETTLEMENT -> 0xE0B040;
            case FURNACE -> 0xD05030;
            default -> 0xFFFFFF;
        };
    }

    /** 小地图上显示的一两个字母。 */
    public static String symbol(String kind) {
        return switch (normalize(kind)) {
            case ORE_SITE -> "O";
            case SETTLEMENT -> "S";
            case FURNACE -> "F";
            default -> "X";
        };
    }

    /** 种类名的译文键。 */
    public static String translationKey(String kind) {
        return "map.trtr.site." + normalize(kind);
    }

    /** 没给名字时的标记名：种类名 + 坐标。 */
    public static String defaultLabel(String kindName, int x, int y, int z) {
        return kindName + " (" + x + ", " + y + ", " + z + ")";
    }

    private SiteKinds() {}
}
