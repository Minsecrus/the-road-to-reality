package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.trtr.process.ForgeHeat.Zone;
import com.trtr.process.Forging.Effect;
import com.trtr.process.Forging.Outcome;
import com.trtr.process.Forging.Product;
import com.trtr.process.Forging.State;
import com.trtr.process.Forging.Strike;
import org.junit.jupiter.api.Test;

/** docs/013 锻打：工件温度表、操作表、密实化、成品表。 */
class ForgingTest {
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
