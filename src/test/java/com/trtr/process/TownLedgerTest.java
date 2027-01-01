package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.TownLedger.Bid;
import com.trtr.process.TownLedger.Line;
import com.trtr.process.TownLedger.Market;
import com.trtr.process.TownLedger.Use;
import org.junit.jupiter.api.Test;

/** docs/021 邻近聚落：邻镇的账一件不多一件不少，买卖跟着用度走；运费跟着真的路走。 */
class TownLedgerTest {
    private static final Map<String, Double> VALUES = Map.of("ore", 10.0, "wool", 0.5, "charcoal", 0.25);

    /** 平常的天气：羊毛顶衣服，炭顶柴。 */
    private static final Market MARKET = new Market() {
        @Override
        public double value(String good) {
            return VALUES.getOrDefault(good, Double.NaN);
        }

        @Override
        public double perPersonDay(Need need) {
            return need == Need.WARMTH ? 0.1 : need == Need.SALT ? 0.3 : 0.02;
        }

        @Override
        public Use ownUse(String good) {
            return good.equals("wool") ? new Use(Need.CLOTHING, 0.5) : good.equals("charcoal") ? new Use(Need.WARMTH, 0.25) : null;
        }
    };

    private static TownLedger town(double ore) {
        TownLedger town = new TownLedger(30, 8, 40, List.of(new Line("ore", ore, 0), new Line("wool", Double.POSITIVE_INFINITY, 0),
                new Line("charcoal", Double.POSITIVE_INFINITY, 0)));
        town.settleIn(MARKET);
        return town;
    }

    private static Line line(TownLedger town, String good) {
        return town.lines().stream().filter(line -> line.good().equals(good)).findFirst().orElseThrow();
    }

    private static int sellOff(TownLedger town, String good) {
        int all = (int) Math.floor(line(town, good).stock());
        town.sell(good, all);
        return all;
    }

    @Test
    void everyPieceSoldCameOutOfTheGroundAndTheGroundRunsOut() {
        TownLedger town = town(60);
        double inTheGround = line(town, "ore").reserve() + line(town, "ore").stock();
        double sold = 0;
        for (int day = 0; day < 400; day++) {
            town.day(MARKET);
            if (day % 20 == 0) sold += sellOff(town, "ore");
            assertEquals(inTheGround, sold + line(town, "ore").stock() + line(town, "ore").reserve(), 1e-6, "day " + day);
        }
        assertEquals(0, line(town, "ore").reserve(), 1e-9, "a year and more of digging empties the lode");
        assertTrue(Double.isNaN(town.ask("ore", MARKET)) && !Double.isNaN(town.ask("wool", MARKET)), "then they live off their sheep");
        assertTrue(town.people() > 0 && !town.lacking().contains(Need.FOOD), "and nobody starves who grows his own food");
    }

    @Test
    void theyBuyWhatTheyUseUntilTheyHaveEnoughAndPayLessForEveryPiece() {
        TownLedger town = town(1000);
        Use salt = new Use(Need.SALT, 3);
        Bid first = town.bid(salt, 3, 1, 1000, Hoard.FOREVER, MARKET), all = town.bid(salt, 3, 1000, 10_000, Hoard.FOREVER, MARKET);
        assertTrue(first.total() > 3 && all.count() < 1000 && all.total() < first.total() * all.count(), "short of salt they pay well, for a while: " + first + all);
        assertEquals(0, town.bid(salt, 3, 1000, 2, Hoard.FOREVER, MARKET).count(), "without money they buy nothing");
        town.buy(all);
        assertEquals(0, town.bid(salt, 3, 1000, 10_000, Hoard.FOREVER, MARKET).count(), "enough is enough");
        for (int day = 0; day < 15; day++) town.day(MARKET);
        int again = town.bid(salt, 3, 1000, 10_000, Hoard.FOREVER, MARKET).count();
        assertTrue(again > 0 && again < all.count(), "what they have eaten they buy again: " + again + " after " + all.count());
        assertEquals(0, town.bid(new Use(Need.FOOD, 1), 1, 1, 0, Hoard.FOREVER, MARKET).count());

        // the scarcer their own wares the dearer, and a full store stops the work
        double full = town.ask("wool", MARKET);
        sellOff(town, "wool");
        town.day(MARKET);
        assertTrue(town.ask("wool", MARKET) > full, "an empty store asks more: " + town.ask("wool", MARKET) + " against " + full);
        for (int day = 0; day < 300; day++) town.day(MARKET);
        double stock = line(town, "wool").stock();
        town.day(MARKET);
        assertEquals(stock, line(town, "wool").stock(), 2, "nobody shears for a full store");
    }

    /** 卖给他们盐和工具，他们做得出更多东西来换。 */
    @Test
    void aTownWellSuppliedMakesMoreAndAnAbsenceIsTheSameAsDayByDay() {
        EnumMap<Need, Hoard> plenty = new EnumMap<>(Need.class);
        for (Need need : Need.values()) plenty.put(need, new Hoard(Hoard.FOREVER, 1e6));
        TownLedger poor = town(1000), rich = town(1000);
        rich.restore(plenty, java.util.Set.of(), 0, 0);
        for (TownLedger town : List.of(poor, rich)) {
            sellOff(town, "ore");
            for (int day = 0; day < 10; day++) town.day(MARKET);
        }
        assertTrue(line(rich, "ore").stock() > 1.2 * line(poor, "ore").stock(), line(rich, "ore").stock() + " against " + line(poor, "ore").stock());
    }

    /** 渔村：鱼放三天，仓里只存得住几天的，冷了放得久；卖出去的先是存得久的那几批。 */
    @Test
    void fishGoesOffInTheStoreAndInTheLarder() {
        Market sea = new Market() {
            @Override
            public double value(String good) {
                return 0.3;
            }

            @Override
            public double perPersonDay(Need need) {
                return 0.02;
            }

            @Override
            public Use ownUse(String good) {
                return null;
            }

            @Override
            public double keeps(String good) {
                return 3;
            }
        };
        TownLedger town = new TownLedger(30, 8, 40, List.of(new Line("cod", Double.POSITIVE_INFINITY, 0)));
        town.settleIn(sea);
        for (int day = 0; day < 30; day++) town.day(sea);
        Hoard fish = town.lines().getFirst().hoard();
        assertTrue(fish.batches().stream().allMatch(batch -> batch.left() >= 0 && batch.left() <= 3), "nothing older than three days: " + fish.batches());
        double oldest = fish.batches().getFirst().left();
        assertEquals(oldest, town.sell("cod", 1).getFirst().left(), 1e-9);
        int enough = town.bid(new Use(Need.FOOD, 1), 1, 1000, 1e6, 3, sea).count();
        assertTrue(enough <= 3 * town.people() && enough > 0, "no more fresh fish than they eat in three days: " + enough);
        Bid eaten = town.bid(new Use(Need.FOOD, 1), 1, 60, 1e6, 3, sea);
        double grain = town.larder(Need.FOOD);
        town.buy(eaten);
        for (int day = 0; day < 4; day++) town.day(sea);
        assertTrue(town.pantry(Need.FOOD).batches().stream().allMatch(batch -> batch.left() == Hoard.FOREVER), "eaten first, or thrown out");
        assertTrue(town.larder(Need.FOOD) >= grain - 1e-6, "and the grain was spared meanwhile: " + town.larder(Need.FOOD) + " of " + grain);
    }

    @Test
    void freightIsPaidForEveryBlockOfTheWay() {
        Way wild = Way.untrodden(1000), porch = new Way(1268, 0, 0, 32, 0, 0), road = new Way(0, 0, 0, 1300, 0, 0), river = new Way(20, 0, 0, 0, 0, 1280);
        double none = Freight.cheapest(wild).perKg();
        assertTrue(Freight.cheapest(porch).perKg() > 0.95 * none, "paving the home ground alone is next to nothing");
        assertTrue(Freight.cheapest(road).perKg() < none / 5, "a cart on a made road carries for a fraction: " + Freight.cheapest(road).perKg() + " against " + none);
        assertTrue(Freight.cheapest(river).perKg() < none / 10 && river.navigable() && !road.navigable(), "and a boat for less");
        assertTrue(Freight.cheapest(new Way(0, 0, 0, 1300, 0, 0)).capacityKg() > Freight.cheapest(new Way(0, 1300, 0, 0, 0, 0)).capacityKg(), "the worst stretch sets the load");
        // over a long way stone is not worth carrying and tin is, and nothing is worth selling back to the same man
        double far = Freight.cheapest(Way.untrodden(3000)).perKg(), stone = 1.2 * far, tin = 0.6 * far;
        assertTrue(TradeRules.bid(0.05, stone) == 0 && TradeRules.bid(100, tin) > 80, stone + " " + tin);
        assertTrue(TradeRules.ask(100, tin) > TradeRules.bid(100, tin));
    }
}
