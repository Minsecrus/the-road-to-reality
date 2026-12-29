package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.process.ForgeHeat.Zone;
import com.trtr.process.Forging.Effect;
import com.trtr.process.Forging.Outcome;
import com.trtr.process.Forging.Product;
import com.trtr.process.Forging.State;
import com.trtr.process.Forging.Stock;
import com.trtr.process.Forging.Strike;
import org.junit.jupiter.api.Test;

/** docs/013 锻打：工件温度表、操作表、密实化、成品表。 */
class ForgingTest {
    @Test
    void temperatureWindowsOfWroughtIron() {
        assertEquals(Zone.COLD, ForgeHeat.zone(0.05, 1099));
        assertEquals(Zone.FORGE, ForgeHeat.zone(0.05, 1100));
        assertEquals(Zone.FORGE, ForgeHeat.zone(0.05, 1499));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.05, 1500));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.05, 1650));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.05, 1700));
        assertEquals(Zone.BURNING, ForgeHeat.zone(0.05, 1701));
        assertFalse(ForgeHeat.windows(0.05).ruinedByBurning(), "wrought iron burns away at 5% a second instead");
        assertEquals(ForgeHeat.WROUGHT_IRON, ForgeHeat.windows(0.0));
        assertEquals(0.05, ForgeHeat.BURN_LOSS_PER_SECOND, 1e-9);
    }

    @Test
    void temperatureWindowsOfHighCarbonSteel() {
        assertEquals(Zone.COLD, ForgeHeat.zone(0.8, 1049));
        assertEquals(Zone.FORGE, ForgeHeat.zone(0.8, 1050));
        assertEquals(Zone.FORGE, ForgeHeat.zone(0.8, 1399));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.8, 1400));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.8, 1500));
        assertEquals(Zone.BURNING, ForgeHeat.zone(0.8, 1501));
        assertTrue(ForgeHeat.windows(0.8).ruinedByBurning(), "overheated steel is scrap");
        assertEquals(ForgeHeat.HIGH_CARBON_STEEL, ForgeHeat.windows(1.2));
        // Between the two columns the limits move linearly with carbon.
        assertEquals(1450, ForgeHeat.windows(0.45).weldFromK(), 1e-9);
        assertEquals(1600, ForgeHeat.windows(0.45).burnFromK(), 1e-9);
    }

    @Test
    void pieceCoolsThreePercentASecondTowardsAmbient() {
        assertEquals(1500, ForgeHeat.cooled(1500, 0), 1e-9);
        assertEquals(Heat.AMBIENT_K + (1500 - Heat.AMBIENT_K) * 0.97, ForgeHeat.cooled(1500, 20), 1e-9);
        assertEquals(Heat.AMBIENT_K + (1500 - Heat.AMBIENT_K) * Math.pow(0.97, 10), ForgeHeat.cooled(1500, 200), 1e-9);
        assertEquals(Heat.AMBIENT_K, ForgeHeat.cooled(1500, 20 * 600), 0.01);
        assertEquals(Heat.AMBIENT_K, ForgeHeat.cooled(200, 20), 1e-9);
        // One heat from the top of the forging range lasts 13 seconds: six to eight blows at one every 1.5-2 s.
        int seconds = 0;
        while (ForgeHeat.cooled(1500, 20L * (seconds + 1)) >= 1100) seconds++;
        assertEquals(13, seconds);
    }

    @Test
    void hearthTemperatures() {
        assertEquals(Heat.AMBIENT_K, ForgeHeat.hearthTarget(null, true, true), 1e-9);
        assertEquals(1300, ForgeHeat.hearthTarget(Heat.Fuel.CHARCOAL, false, false), 1e-9, "forging heat without blast");
        assertEquals(1300, ForgeHeat.hearthTarget(Heat.Fuel.CHARCOAL, false, true), 1e-9);
        assertEquals(1550, ForgeHeat.hearthTarget(Heat.Fuel.CHARCOAL, true, false), 1e-9, "welding heat with blast");
        assertEquals(1750, ForgeHeat.hearthTarget(Heat.Fuel.CHARCOAL, true, true), 1e-9, "hard pumping can burn the iron");
        assertTrue(ForgeHeat.hardPump(2), "pumping again within two seconds is pumping hard");
        assertFalse(ForgeHeat.hardPump(3), "a steady stroke every few seconds is not");
        assertEquals(Zone.BURNING, ForgeHeat.zone(0.05, 1750));
        assertEquals(Zone.WELD, ForgeHeat.zone(0.05, 1550));
        assertEquals(Zone.BURNING, ForgeHeat.zone(0.8, 1550), "the blast that welds iron burns steel");
        double piece = Heat.AMBIENT_K;
        for (int i = 0; i < 80; i++) piece = ForgeHeat.inFire(piece, 1550);
        assertEquals(Zone.WELD, ForgeHeat.zone(0.05, piece), "a cold bloom reaches welding heat in well under two minutes");
        assertEquals(1000 - 0.03 * 400, ForgeHeat.inFire(1000, 600), 1e-9, "a dying fire cools the piece");
    }

    @Test
    void temperColoursPassOneASecondInAnOpenFire() {
        double piece = Heat.AMBIENT_K;
        java.util.Set<com.trtr.chem.IronProperties.Temper> seen = new java.util.LinkedHashSet<>();
        for (int second = 0; second < 9; second++) {
            piece = ForgeHeat.inFire(piece, 1300);
            seen.add(com.trtr.chem.IronProperties.Temper.of(piece));
        }
        assertEquals(List.of(com.trtr.chem.IronProperties.Temper.values()), List.copyOf(seen),
                "every temper colour is visible for a step on the way up");
    }

    @Test
    void strikeTable() {
        State start = State.ZERO;
        assertEquals(new State(1, -1, 0, 0), start.after(Strike.DRAW));
        assertEquals(new State(-1, 1, 0, 0), start.after(Strike.UPSET));
        assertEquals(new State(0, 0, 1, 0), start.after(Strike.BEND));
        assertEquals(new State(0, 0, 0, 1), start.after(Strike.PUNCH));
        assertEquals(start, start.after(Strike.DRAW).after(Strike.UPSET), "an extra blow is undone by its opposite");
        assertEquals(start, start.after(Strike.FINISH));
        State extreme = start;
        for (int i = 0; i < 10; i++) extreme = extreme.after(Strike.DRAW).after(Strike.BEND);
        assertEquals(new State(4, -4, 4, 0), extreme, "the state stays within small integers");
    }

    @Test
    void productTable() {
        // docs/013: 镐头 拔长 2 弯折 1 冲孔 1（3 条）
        assertEquals(List.of(Product.PICKAXE_HEAD), Forging.matching(Stock.BAR, 3, State.of(2, 0, 1, 1)));
        // 斧头 镦粗 1 拔长 1 冲孔 1（3 条）
        assertEquals(List.of(Product.AXE_HEAD), Forging.matching(Stock.BAR, 3, State.of(1, 1, 0, 1)));
        // 锹头 拔长 2 镦粗 1（1 条）
        assertEquals(List.of(Product.SHOVEL_HEAD), Forging.matching(Stock.BAR, 1, State.of(2, 1, 0, 0)));
        // 刀、凿 拔长 2（1 条）
        assertEquals(List.of(Product.KNIFE_HEAD, Product.CHISEL_HEAD), Forging.matching(Stock.BAR, 1, State.of(2, 0, 0, 0)));
        assertEquals(Product.CHISEL_HEAD, Product.KNIFE_HEAD.alternative());
        assertEquals(Product.KNIFE_HEAD, Product.CHISEL_HEAD.alternative());
        assertEquals(Product.NAILS, Product.NAILS.alternative());
        // 钉 ×8 拔长 3（1 条）
        assertEquals(List.of(Product.NAILS), Forging.matching(Stock.BAR, 1, State.of(3, 0, 0, 0)));
        assertEquals(8, Product.NAILS.count());
        // 铁板 镦粗 3（2 条）
        assertEquals(List.of(Product.PLATE), Forging.matching(Stock.BAR, 2, State.of(0, 3, 0, 0)));
        // 铁管 铁板弯折 2 + 焊合（1 板）
        assertEquals(List.of(Product.PIPE), Forging.matching(Stock.PLATE, 1, State.of(0, 0, 2, 0)));
        assertTrue(Product.PIPE.needsWeld());
        // 链环 ×4 拔长 2 弯折 2 + 焊合（1 条）
        assertEquals(List.of(Product.CHAIN), Forging.matching(Stock.BAR, 1, State.of(2, 0, 2, 0)));
        assertTrue(Product.CHAIN.needsWeld());
        assertEquals(4, Product.CHAIN.count());
        assertFalse(Product.PICKAXE_HEAD.needsWeld());
        // Wrong stock or an unfinished state gives nothing.
        assertTrue(Forging.matching(Stock.BAR, 1, State.of(2, 0, 1, 1)).isEmpty());
        assertTrue(Forging.matching(Stock.BAR, 3, State.of(2, 0, 1, 0)).isEmpty());
        assertTrue(Forging.matching(Stock.BAR, 1, State.ZERO).isEmpty());
    }

    @Test
    void everyProductHasItsOwnRecipeApartFromKnifeAndChisel() {
        for (Product product : Product.values()) {
            List<Product> same = Forging.matching(product.stock(), product.bars(), product.target());
            if (product == Product.KNIFE_HEAD || product == Product.CHISEL_HEAD) {
                assertEquals(2, same.size());
            } else {
                assertEquals(List.of(product), same);
            }
            assertTrue(product.bars() <= Forging.MAX_STOCK);
        }
    }

    @Test
    void slagExpulsion() {
        Outcome first = Forging.strike(Zone.WELD, State.ZERO, 25, 0, Strike.DRAW);
        assertEquals(17.5, first.slagPercent(), 1e-9, "a welding-heat blow expels 30% of the slag present");
        assertEquals(Effect.SHAPED, first.effect());
        assertEquals(25, Forging.strike(Zone.FORGE, State.ZERO, 25, 0, Strike.DRAW).slagPercent(), 1e-9,
                "below welding heat the slag stays in");
        Outcome fold = Forging.strike(Zone.WELD, new State(2, -2, 1, 1), 10, 0, Strike.BEND);
        assertEquals(Effect.FOLDED, fold.effect());
        assertEquals(5, fold.slagPercent(), 1e-9, "a fold-weld halves it");
        assertEquals(State.ZERO, fold.state(), "and turns the piece back into plain stock");
        assertEquals(8, Forging.strikesToBarGrade(Forging.BLOOM_SLAG_PERCENT), "a 25% bloom needs eight welding blows");
        double slag = 25;
        for (int i = 0; i < 8; i++) slag = Forging.strike(Zone.WELD, State.ZERO, slag, 0, Strike.UPSET).slagPercent();
        assertTrue(slag < Forging.BAR_SLAG_PERCENT && slag > 1.4);
        assertEquals(25 * 0.55, Forging.strike(Zone.WELD, State.ZERO, 25, 0, Strike.DRAW, Forging.EXPEL_PER_POWER_STRIKE)
                .slagPercent(), 1e-9, "the water-powered hammer expels 45%");
        assertEquals(2, Forging.barsFrom(25));
        assertEquals(3, Forging.barsFrom(30));
        assertEquals(0, Forging.barsFrom(9.9));
    }

    @Test
    void coldStrikesHardenThenCrack() {
        State shape = new State(1, -1, 0, 0);
        int hardening = 0;
        for (int blow = 1; blow <= 5; blow++) {
            Outcome outcome = Forging.strike(Zone.COLD, shape, 1, hardening, Strike.DRAW);
            assertEquals(Effect.HARDENED, outcome.effect());
            assertEquals(shape, outcome.state(), "cold iron does not move");
            hardening = outcome.workHardening();
            assertEquals(blow, hardening);
        }
        assertEquals(Effect.CRACKED, Forging.strike(Zone.COLD, shape, 1, hardening, Strike.DRAW).effect());
        assertEquals(0, Forging.strike(Zone.FORGE, shape, 1, 3, Strike.DRAW).workHardening(), "hot work leaves no hardening");
        assertEquals(Effect.CRUMBLED, Forging.strike(Zone.BURNING, shape, 1, 0, Strike.DRAW).effect());
    }

    @Test
    void stoneAnvilMayCrackEveryFiftyBlows() {
        assertFalse(Forging.stoneAnvilCracks(49, 0.0));
        assertTrue(Forging.stoneAnvilCracks(50, 0.49));
        assertFalse(Forging.stoneAnvilCracks(50, 0.5));
        assertFalse(Forging.stoneAnvilCracks(51, 0.0));
        assertTrue(Forging.stoneAnvilCracks(100, 0.0));
        assertFalse(Forging.stoneAnvilCracks(0, 0.0));
        assertEquals(3, Forging.STONE_HAMMER_WEAR);
    }
}
