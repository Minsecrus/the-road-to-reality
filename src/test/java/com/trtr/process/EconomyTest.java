package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.trtr.process.Economy.Route;
import org.junit.jupiter.api.Test;

/** docs/021 四：价值递归、种子与路线、找零。 */
class EconomyTest {
    private static final Path SEEDS = Path.of("src/main/resources/data/trtr/trtr/economy/settlers.json");
    private static final Map<String, Double> NONE = Map.of();

    /** 游戏里的那一套：数据包里的种子 + 模块自带的路线。 */
    private static Economy shipped() throws IOException {
        Economy economy = new Economy();
        EconomyRoutes.registerDefaults(economy);
        // The generated file is a two-level object of numbers: "item": { "level": value, ... }.
        String json = Files.readString(SEEDS, StandardCharsets.UTF_8);
        Matcher item = Pattern.compile("\"([#a-z0-9_:/.]+)\"\\s*:\\s*\\{([^{}]*)\\}").matcher(json);
        int count = 0;
        while (item.find()) {
            Matcher level = Pattern.compile("\"(\\d+)\"\\s*:\\s*([0-9.eE+-]+)").matcher(item.group(2));
            while (level.find()) {
                economy.setSeed(item.group(1), Integer.parseInt(level.group(1)), Double.parseDouble(level.group(2)));
                count++;
            }
        }
        assertTrue(count > 20, "seed file parsed: " + count);
        return economy;
    }

    @Test
    void valueRecursesThroughIntermediatesAlongTheCheapestRoute() {
        Economy economy = new Economy();
        economy.setSeed("ore", 0, 10);
        economy.addRoute(Route.of("dress", "concentrate", 1, Map.of("ore", 1.0), 2, NONE, 0));
        economy.addRoute(Route.of("hand", "metal", 1, Map.of("concentrate", 2.0), 8, NONE, 0));
        economy.addRoute(Route.of("blast", "metal", 1, Map.of("concentrate", 2.0), 1, NONE, 5));
        economy.addRoute(Route.of("tool", "axe", 1, Map.of("metal", 3.0), 2, NONE, 0));
        double concentrate = 10 + 2 * Economy.WAGE_PER_HOUR;
        assertEquals(2 * concentrate + 2, economy.baseValue("metal", 4), 1e-9);
        assertEquals("hand", economy.cheapestRoute("metal", 4).id());
        assertEquals(2 * concentrate + 0.25, economy.baseValue("metal", 5), 1e-9, "the new furnace makes metal cheaper");
        assertEquals("blast", economy.cheapestRoute("metal", 5).id());
        assertEquals(3 * (2 * concentrate + 0.25) + 0.5, economy.baseValue("axe", 5), 1e-9);
        assertNull(economy.cheapestRoute("ore", 5), "seeded raw material has no route");
    }

    @Test
    void recyclingLoopsDoNotDriveValuesDown() {
        Economy economy = new Economy();
        economy.setSeed("ore", 0, 10);
        economy.addRoute(Route.of("smelt", "metal", 1, Map.of("ore", 1.0), 1, NONE, 0));
        economy.addRoute(Route.of("tool", "axe", 1, Map.of("metal", 3.0), 1, NONE, 0));
        economy.addRoute(Route.of("remelt", "metal", 3, Map.of("axe", 1.0), 1, NONE, 0));
        assertEquals(10.25, economy.baseValue("metal", 0), 1e-9);
        assertEquals(31.0, economy.baseValue("axe", 0), 1e-9);
    }

    @Test
    void aCheaperSeedBeatsARouteAndSeedsStepWithLevel() {
        Economy economy = new Economy();
        economy.setSeed("salt", 0, 3);
        economy.setSeed("salt", 5, 1);
        economy.setSeed("salt", 8, 0.2);
        economy.setSeed("brine", 0, 0.1);
        economy.addRoute(Route.of("boil", "salt", 1, Map.of("brine", 1.0), 6, NONE, 0));
        assertEquals(1.6, economy.baseValue("salt", 2), 1e-9, "boiling brine is cheaper than the traded seed");
        assertEquals(1.0, economy.baseValue("salt", 5), 1e-9);
        assertEquals(1.0, economy.baseValue("salt", 7), 1e-9);
        assertEquals(0.2, economy.baseValue("salt", 8), 1e-9);
    }

    @Test
    void shippedRoutesPriceEveryIntermediate() throws IOException {
        Economy economy = shipped();
        for (Route route : economy.routes()) {
            assertTrue(economy.known(route.output(), 8), route.id() + " has an unpriced input");
        }
        double bronze = economy.baseValue(EconomyRoutes.BRONZE_INGOT, 3);
        assertTrue(bronze > economy.baseValue(EconomyRoutes.COPPER_INGOT, 3)
                && bronze < economy.baseValue(EconomyRoutes.TIN_INGOT, 3), "bronze sits between copper and tin: " + bronze);
        assertEquals("wrought_iron_trip_hammer", economy.cheapestRoute(EconomyRoutes.WROUGHT_IRON_BAR, 6).id());
        assertEquals("wrought_iron_hand", economy.cheapestRoute(EconomyRoutes.WROUGHT_IRON_BAR, 5).id());
    }

    /** 找零先用值钱的，不超过手头件数；给出的加零头等于应找的。 */
    @Test
    void changeIsMadeInTheLargestPiecesFirst() {
        Map<String, Double> values = Map.of("salt", 3.0, "cloth", 1.2, "ring", 0.5);
        TradeRules.Change change = TradeRules.change(8.0, values, Map.of("salt", 2, "cloth", 10, "ring", 10));
        assertEquals(Map.of("salt", 2, "cloth", 1, "ring", 1), change.pieces(), "two salt, then cloth, then a ring");
        assertEquals(0.3, change.remainder(), 1e-9, "what no piece is small enough for stays on account");
        assertEquals(5, TradeRules.change(5, values, Map.of()).remainder(), 1e-9, "an empty till gives no change");
    }
}
