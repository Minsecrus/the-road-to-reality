package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.RoofStability.RockClass;
import org.junit.jupiter.api.Test;

/** docs/019 一、二（顶板）的参考值。 */
class RockBreakRulesTest {
    private static final double STONE = 4.0, GRANITE = 7.0, SANDSTONE = 2.6;

    @Test
    void damageAccumulatesAndNeverExceedsOneHundred() {
        // 石锤 0.5：石头每击 3.125，花岗岩约 1.02
        assertEquals(3.125, RockDamage.increment(RockDamage.HAMMER_STRIKE, STONE), 1e-9);
        assertEquals(1.0204, RockDamage.increment(RockDamage.HAMMER_STRIKE, GRANITE), 1e-4);
        double damage = 0;
        for (int i = 0; i < 8; i++) damage = RockDamage.apply(damage, RockDamage.HAMMER_STRIKE, STONE);
        assertEquals(25.0, damage, 1e-9);
        assertEquals(32, RockDamage.actionsToBreak(0, RockDamage.HAMMER_STRIKE, STONE));
        assertEquals(100.0, RockDamage.apply(90, 120, STONE), 1e-9);
        assertEquals(40.0, RockDamage.apply(40, 0, STONE), 1e-9, "D does not fall back");
        assertEquals(40.0, RockDamage.apply(40, -5, STONE), 1e-9);
    }

    @Test
    void crackedRockMinesFaster() {
        assertEquals(1.0, RockDamage.speedMultiplier(0), 1e-9);
        assertEquals(1.5, RockDamage.speedMultiplier(25), 1e-9);
        assertEquals(2.0, RockDamage.speedMultiplier(50), 1e-9);
        assertEquals(3.0, RockDamage.speedMultiplier(100), 1e-9);
    }

    @Test
    void woodenWedgeSplitsCrackedSandstoneInOneSoaking() {
        // 砂岩 h≈2.6：一根湿木楔加 88.8，从细纹（25）直接裂开
        assertEquals(88.76, RockDamage.increment(RockDamage.WOODEN_WEDGE, SANDSTONE), 0.01);
        assertTrue(RockDamage.broken(RockDamage.apply(RockDamage.WEDGE_MIN_DAMAGE, RockDamage.WOODEN_WEDGE, SANDSTONE)));
        // 板岩和花岗岩一样硬，要一根根打
        assertEquals(7, RockDamage.actionsToBreak(RockDamage.WEDGE_MIN_DAMAGE, RockDamage.WOODEN_WEDGE, GRANITE));
    }

    @Test
    void misfireAndFuse() {
        assertEquals(0.10, Blasting.MISFIRE_CHANCE);
        assertTrue(Blasting.misfires(0.05));
        assertFalse(Blasting.misfires(0.10));
        assertEquals(20, Blasting.fuseTicks(1));
        assertEquals(100, Blasting.fuseTicks(5));
        assertTrue(Blasting.dudIsLive(1000, 500));
        assertFalse(Blasting.dudIsLive(1100, 500), "safe after thirty seconds");
    }

    @Test
    void onlyTheShortSideCounts() {
        // 3 格宽的长巷道：石头（5）稳，页岩（2）不稳
        assertFalse(RoofStability.exceeds(RockClass.MEDIUM, 3, 40));
        assertTrue(RoofStability.exceeds(RockClass.WEAK, 3, 40));
        assertFalse(RoofStability.exceeds(RockClass.WEAK, 2, 40));
        assertFalse(RoofStability.exceeds(RockClass.HARD, 7, 7));
        assertTrue(RoofStability.exceeds(RockClass.HARD, 8, 8));
        assertTrue(RoofStability.collapses(RockClass.WEAK, 3, 3, 0.11));
        assertFalse(RoofStability.collapses(RockClass.WEAK, 3, 3, 0.12));
        assertFalse(RoofStability.collapses(RockClass.WEAK, 2, 2, 0.0), "within span never falls");
        assertEquals(0.88 * 0.88, RoofStability.survival(RockClass.WEAK, 2), 1e-9);
    }

    @Test
    void aPropInTheMiddleBreaksUpTheSpan() {
        boolean[][] roof = new boolean[3][3];
        for (boolean[] row : roof) java.util.Arrays.fill(row, true);
        assertEquals(3, RoofStability.run(roof, 0, 0, true));
        assertTrue(RoofStability.unstable(RockClass.WEAK, roof, 1, 1));
        assertTrue(RoofStability.unstable(RockClass.WEAK, roof, 0, 2));
        // 木支柱撑住正上方和四邻，只剩四个角
        roof[1][1] = roof[0][1] = roof[2][1] = roof[1][0] = roof[1][2] = false;
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) assertFalse(RoofStability.unstable(RockClass.WEAK, roof, x, z));
        }
        assertEquals(1, RoofStability.run(roof, 0, 0, true));
        assertEquals(0, RoofStability.run(roof, 1, 1, true));
    }
}
