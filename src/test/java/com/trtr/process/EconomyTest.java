package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Economy.Route;
import com.trtr.process.TradeRules.Good;
import org.junit.jupiter.api.Test;

/** docs/021 四：价值递归、稀缺系数、参考量级表、币值、行商。 */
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

    private static void near(double expected, double actual, String what) {
        assertEquals(expected, actual, expected * 0.1, what);
    }

    @Test
    void valueIsMaterialsPlusLabourPlusFuel() {
        Economy economy = new Economy();
        economy.setSeed("ore", 0, 10);
        economy.setSeed("coal", 0, 1);
        economy.addRoute(Route.of("smelt", "metal", 2, Map.of("ore", 3.0), 4, Map.of("coal", 2.0), 0));
        assertEquals((3 * 10 + 4 * Economy.WAGE_PER_HOUR + 2 * 1) / 2, economy.baseValue("metal", 0), 1e-9);
        assertTrue(Double.isNaN(economy.baseValue("unobtainium", 0)));
        assertFalse(economy.known("unobtainium", 8));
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
    void scarcityRunsFromHalfToThree() {
        assertEquals(1.0, Economy.scarcity(50, 10), 1e-9, "five days of stock is normal");
        assertEquals(0.5, Economy.scarcity(1000, 10), 1e-9);
        assertEquals(3.0, Economy.scarcity(1, 10), 1e-9);
        assertEquals(3.0, Economy.scarcity(0, 10), 1e-9);
        assertEquals(2.0, Economy.scarcity(25, 10), 1e-9);
        assertEquals(1.0, Economy.scarcity(0, 0), 1e-9, "no consumption, no signal");
        assertEquals(80, Economy.localPrice(40, 25, 10), 1e-9);
    }

    /** docs/021 参考量级表里已经有对应物品的行。盐、钢条、银锭、硫酸、铝锭还没有物品。 */
    @Test
    void referenceTable() throws IOException {
        Economy economy = shipped();
        for (int level : new int[] {2, 5, 8}) {
            assertEquals(1.0, economy.baseValue(Economy.RATION, level), 1e-9);
        }
        near(2.0, 8 * economy.baseValue(EconomyRoutes.CHARCOAL, 2), "charcoal x8, level 2");
        near(1.5, 8 * economy.baseValue(EconomyRoutes.CHARCOAL, 5), "charcoal x8, level 5");
        near(1.0, 8 * economy.baseValue(EconomyRoutes.CHARCOAL, 8), "charcoal x8, level 8");
        near(40, economy.baseValue(EconomyRoutes.COPPER_INGOT, 2), "copper ingot, level 2");
        near(15, economy.baseValue(EconomyRoutes.COPPER_INGOT, 5), "copper ingot, level 5");
        near(4, economy.baseValue(EconomyRoutes.COPPER_INGOT, 8), "copper ingot, level 8");
        near(200, economy.baseValue(EconomyRoutes.TIN_INGOT, 2), "tin ingot, level 2");
        near(80, economy.baseValue(EconomyRoutes.TIN_INGOT, 5), "tin ingot, level 5");
        near(15, economy.baseValue(EconomyRoutes.TIN_INGOT, 8), "tin ingot, level 8");
        near(12, economy.baseValue(EconomyRoutes.WROUGHT_IRON_BAR, 5), "wrought iron bar, level 5");
        near(1.5, economy.baseValue(EconomyRoutes.WROUGHT_IRON_BAR, 8), "wrought iron bar, level 8");
        assertTrue(Double.isNaN(economy.baseValue(EconomyRoutes.WROUGHT_IRON_BAR, 3)), "no iron before the iron age");
        assertTrue(Double.isNaN(economy.baseValue(EconomyRoutes.COPPER_INGOT, 1)), "no copper route before level 2");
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

    @Test
    void coinIsWorthItsMetalAndDebasedCoinIsDiscounted() {
        double copperPerMol = 15.0 / 10;
        Mixture fine = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, Coinage.COIN_MOL);
        assertEquals(1.0, Coinage.fineness(fine), 1e-9);
        assertEquals(1.5, Coinage.value(fine, metal -> copperPerMol, Coinage.fineness(fine)), 1e-9);

        Mixture debased = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 0.7).plus(TRTRSubstances.IRON, 0.3);
        assertEquals(0.7, Coinage.fineness(debased), 1e-9);
        assertEquals(TRTRSubstances.COPPER, Coinage.nominal(debased));
        assertEquals(0.7 * 1.5 * Coinage.DEBASED_FACTOR, Coinage.value(debased, metal -> copperPerMol, 0.7), 1e-9);
        assertEquals(0.7 * 1.5, Coinage.value(debased, metal -> copperPerMol, 1.0), 1e-9,
                "an assayer who is fooled still pays only for the copper, but without the penalty");

        Mixture slag = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 1);
        assertNull(Coinage.nominal(slag));
        assertEquals(0, Coinage.value(slag, metal -> copperPerMol, 0), 1e-9);
    }

    @Test
    void traderStockUnlocksByLevelAndPricesIncludeFreight() {
        List<Good> all = List.of(new Good("seeds", 1, 16, 1.5), new Good("tin", 2, 8, 1.5), new Good("sulfur", 4, 8, 2.0));
        assertEquals(0, TradeRules.stock(all, 0).size());
        assertEquals(List.of("seeds"), TradeRules.stock(all, 1).stream().map(Good::item).toList());
        assertEquals(List.of("seeds", "tin"), TradeRules.stock(all, 3).stream().map(Good::item).toList());
        assertEquals(3, TradeRules.stock(all, 4).size());
        assertEquals(150, TradeRules.sellPrice(100, 1.5), 1e-9);
        assertTrue(TradeRules.canAfford(150, 150));
        assertFalse(TradeRules.canAfford(149.9, 150));
        assertFalse(TradeRules.canAfford(1e9, Double.NaN), "goods of unknown value are not for sale");
    }
}
