package com.trtr.process;

import java.util.Map;

import com.trtr.process.Economy.Route;

/**
 * 移民模块自带的工艺路线（docs/021 价值表）。原料的种子价值在数据包里
 * （{@code data/trtr/trtr/economy/*.json}），这里只有"怎么做"：投料按各工艺的实际配比，
 * 工时随文明等级下降——同一件东西在更高等级有一条更省工的路线，所以技术进步直接体现在价格上。
 */
public final class EconomyRoutes {
    public static final String LOGS = "#minecraft:logs";
    public static final String FIREWOOD = "trtr:firewood";
    public static final String CHARCOAL = "minecraft:charcoal";
    public static final String COPPER_INGOT = "minecraft:copper_ingot";
    public static final String TIN_INGOT = "trtr:tin_ingot";
    public static final String BRONZE_INGOT = "trtr:bronze_ingot";
    public static final String WROUGHT_IRON_BAR = "trtr:wrought_iron_bar";

    private static final Map<String, Double> NONE = Map.of();

    public static void registerDefaults(Economy economy) {
        // 劈柴：一段原木四份木柴。
        economy.addRoute(Route.of("firewood", FIREWOOD, 4, Map.of(LOGS, 1.0), 0.1, NONE, 0));
        // 柴堆烧炭：四份木柴一堆，封严出三块炭（docs/012）。看火的工时随工具和经验下降。
        economy.addRoute(Route.of("charcoal_heap", CHARCOAL, 3, Map.of(FIREWOOD, 4.0), 1.3, NONE, 1));
        economy.addRoute(Route.of("charcoal_heap_iron_tools", CHARCOAL, 3, Map.of(FIREWOOD, 4.0), 0.95, NONE, 5));
        economy.addRoute(Route.of("charcoal_retort", CHARCOAL, 3, Map.of(FIREWOOD, 4.0), 0.6, NONE, 8));
        economy.addRoute(Route.of("rope", "trtr:rope", 1, Map.of("trtr:plant_fiber", 3.0), 0.05, NONE, 0));
        economy.addRoute(Route.of("tempered_clay", "trtr:tempered_clay", 4,
                Map.of("minecraft:clay_ball", 3.0, "minecraft:sand", 1.0), 0.1, NONE, 0));
        // 陶窑：一窑 64 件，烧 4 块炭。
        economy.addRoute(Route.of("brick", "minecraft:brick", 64, Map.of("minecraft:clay_ball", 64.0), 1.0,
                Map.of(CHARCOAL, 4.0), 1));
        // 选矿：砸碎、淘洗。
        economy.addRoute(Route.of("crushed_ore", "trtr:crushed_ore", 1, Map.of("trtr:malachite_chunk", 1.0), 0.25, NONE, 2));
        economy.addRoute(Route.of("ore_concentrate", "trtr:ore_concentrate", 1, Map.of("trtr:crushed_ore", 1.0), 0.5, NONE, 2));
        // 坩埚炉：4 精矿 + 2 炭还原，4 炭作燃料，出 38 mol 铜 = 3.8 锭（docs/012）。
        economy.addRoute(Route.of("copper_crucible", COPPER_INGOT, 3.8, Map.of("trtr:ore_concentrate", 4.0, CHARCOAL, 2.0),
                1.0, Map.of(CHARCOAL, 4.0), 2));
        economy.addRoute(Route.of("tin_crucible", TIN_INGOT, 1, Map.of("trtr:tin_concentrate", 2.0, CHARCOAL, 1.0), 0.5,
                Map.of(CHARCOAL, 1.0), 2));
        // 青铜：九铜一锡。
        economy.addRoute(Route.of("bronze", BRONZE_INGOT, 10, Map.of(COPPER_INGOT, 9.0, TIN_INGOT, 1.0), 1.0,
                Map.of(CHARCOAL, 4.0), 3));
        // 熟铁条：手锻一块海绵铁要两小时、两块炭；有了水力锻锤省到半小时。
        economy.addRoute(Route.of("wrought_iron_hand", WROUGHT_IRON_BAR, 1, Map.of("trtr:iron_bloom", 1.0), 2.0,
                Map.of(CHARCOAL, 2.0), 4));
        economy.addRoute(Route.of("wrought_iron_trip_hammer", WROUGHT_IRON_BAR, 1, Map.of("trtr:iron_bloom", 1.0), 0.5,
                Map.of(CHARCOAL, 1.0), 6));
    }

    private EconomyRoutes() {}
}
