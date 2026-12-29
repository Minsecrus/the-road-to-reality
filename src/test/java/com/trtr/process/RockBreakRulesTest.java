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
    void resistanceIsHardnessSquared() {
        assertEquals(16.0, RockDamage.resistance(STONE), 1e-9);
        assertEquals(49.0, RockDamage.resistance(GRANITE), 1e-9);
    }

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
    void visibleStagesAt25And50And75() {
        assertEquals(0, RockDamage.stage(24.9));
        assertEquals(1, RockDamage.stage(25));
        assertEquals(1, RockDamage.stage(49.9));
        assertEquals(2, RockDamage.stage(50));
        assertEquals(3, RockDamage.stage(75));
        assertEquals(3, RockDamage.stage(99.9));
        assertFalse(RockDamage.broken(99.9));
        assertTrue(RockDamage.broken(100));
    }

    @Test
    void crackedRockMinesFaster() {
        assertEquals(1.0, RockDamage.speedMultiplier(0), 1e-9);
        assertEquals(1.5, RockDamage.speedMultiplier(25), 1e-9);
        assertEquals(2.0, RockDamage.speedMultiplier(50), 1e-9);
        assertEquals(3.0, RockDamage.speedMultiplier(100), 1e-9);
    }

    @Test
    void methodStrengthsMatchTheTable() {
        assertEquals(0.5, RockDamage.HAMMER_STRIKE);
        assertEquals(6.0, RockDamage.WOODEN_WEDGE);
        assertEquals(12.0, RockDamage.IRON_WEDGE);
        assertEquals(4.0, RockDamage.DRILL_STRIKE);
        assertEquals(20.0, RockDamage.PNEUMATIC_DRILL_PER_SECOND);
        assertEquals(120.0, Blasting.STRENGTH_PER_CHARGE);
        assertEquals(20, RockDamage.DRILL_HOLE_STRIKES);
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
    void fireHeatsFourPercentTowards900AndCoolsOnePercent() {
        assertEquals(324.0, FireSetting.heatStep(300), 1e-9);
        assertEquals(894.0, FireSetting.coolStep(900), 1e-9);
        // 012：受热岩面在 60 秒内升到 700 K 以上
        double minute = FireSetting.heatFor(300, 60);
        assertTrue(minute > 700 && minute < 900, "after a minute: " + minute);
        assertEquals(848.2, minute, 0.1);
        assertTrue(FireSetting.heatFor(300, 600) <= FireSetting.FIRE_K);
        assertTrue(FireSetting.coolFor(minute, 600) < FireSetting.SETTLED_K + 5);
        assertTrue(FireSetting.coolFor(minute, 60) > FireSetting.MIN_SHOCK_K, "still worth quenching a minute later");
    }

    @Test
    void quenchStrengthIsTemperatureDifferenceOver25() {
        assertEquals(24.0, FireSetting.quenchStrength(900), 1e-9);
        assertEquals(16.0, FireSetting.quenchStrength(700), 1e-9);
        assertEquals(28.0, FireSetting.quenchStrength(1000), 1e-9);
        assertEquals(8.0, FireSetting.airCooledStrength(900), 1e-9, "one third without water");
        assertEquals(0.0, FireSetting.quenchStrength(324), 1e-9, "a rock kept wet next to a fire never shocks");
        assertEquals(0.0, FireSetting.quenchStrength(300), 1e-9);
    }

    @Test
    void graniteBreaksInThreeQuenchesAndStoneInTwo() {
        // 花岗岩（R = 49）一次 24 的作用加 49 点损伤
        assertEquals(48.98, FireSetting.pulseDamage(24, GRANITE), 0.01);
        assertEquals(3, FireSetting.quenchesToBreak(900, GRANITE));
        assertEquals(3, FireSetting.quenchesToBreak(FireSetting.heatFor(300, 60), GRANITE));
        assertEquals(2, FireSetting.quenchesToBreak(900, STONE));
        assertEquals(2, FireSetting.quenchesToBreak(FireSetting.heatFor(300, 60), STONE));
        assertEquals(FireSetting.MAX_PULSE_DAMAGE, FireSetting.pulseDamage(24, STONE), 1e-9);
        // 不泼水：花岗岩每轮只有 16.3，要七轮
        assertEquals(16.33, FireSetting.pulseDamage(FireSetting.airCooledStrength(900), GRANITE), 0.01);
    }

    @Test
    void blastFallsOffWithDistanceSquared() {
        assertEquals(120.0, Blasting.strength(1, 0, true), 1e-9);
        assertEquals(60.0, Blasting.strength(1, 1, true), 1e-9);
        assertEquals(24.0, Blasting.strength(1, 2, true), 1e-9);
        assertEquals(12.0, Blasting.strength(1, 3, true), 1e-9);
        assertEquals(480.0, Blasting.strength(4, 0, true), 1e-9);
        assertEquals(96.0, Blasting.strength(4, 2, true), 1e-9);
        assertEquals(0.0, Blasting.strength(0, 0, true), 1e-9);
    }

    @Test
    void surfaceChargeDoesOneFifth() {
        assertEquals(24.0, Blasting.strength(1, 0, false), 1e-9);
        assertEquals(Blasting.strength(3, 2, true) / 5, Blasting.strength(3, 2, false), 1e-9);
    }

    @Test
    void oneChargeShattersStoneTwoBlocksOutButGraniteOnlyNextDoor() {
        // 石头 R=16：120 ÷ (1+d²) ≥ 16 → d ≤ 2.55；花岗岩 R=49 → d ≤ 1.2
        assertEquals(2.55, Blasting.breakRadius(1, true, STONE), 0.01);
        assertEquals(1.20, Blasting.breakRadius(1, true, GRANITE), 0.01);
        assertTrue(RockDamage.broken(RockDamage.apply(0, Blasting.strength(1, 2, true), STONE)));
        assertFalse(RockDamage.broken(RockDamage.apply(0, Blasting.strength(1, 3, true), STONE)));
        assertEquals(75.0, RockDamage.apply(0, Blasting.strength(1, 3, true), STONE), 1e-9);
        // 摊在花岗岩表面的一份药炸不碎它
        assertTrue(Blasting.breakRadius(1, false, GRANITE) < 0);
        assertTrue(Blasting.reach(4, true) <= Blasting.MAX_RADIUS);
        assertTrue(Blasting.reach(1, false) < Blasting.reach(1, true));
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
    void roofTableSpansAndChances() {
        assertEquals(7, RockClass.HARD.span());
        assertEquals(0.02, RockClass.HARD.collapseChancePerMinute());
        assertEquals(5, RockClass.MEDIUM.span());
        assertEquals(0.04, RockClass.MEDIUM.collapseChancePerMinute());
        assertEquals(4, RockClass.LAYERED.span());
        assertEquals(0.06, RockClass.LAYERED.collapseChancePerMinute());
        assertEquals(2, RockClass.WEAK.span());
        assertEquals(0.12, RockClass.WEAK.collapseChancePerMinute());
        assertEquals(1, RockClass.LOOSE.span());
        assertEquals(8, RoofStability.SCAN_RADIUS);
        assertEquals(200, RoofStability.WARNING_TICKS);
        assertEquals(1200, RoofStability.ROLL_TICKS);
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
