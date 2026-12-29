package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.MineSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** docs/019「通风」「排水」的参考值。 */
class MineWorksRulesTest {
    @Test
    void oxygenFallsAsFlamesBurn() {
        assertEquals(0.21, MineAir.oxygenFraction(0, 16, 0), 1e-12);
        // 16 格的死巷道：一支火把烧到变暗、熄灭各要多久
        double toDim = (0.21 - 0.17) * 40 * 16 / MineAir.TORCH_OXYGEN;
        double toOut = (0.21 - 0.12) * 40 * 16 / MineAir.TORCH_OXYGEN;
        assertEquals(512, toDim, 1e-6);
        assertEquals(1152, toOut, 1e-6);
        assertTrue(MineAir.oxygenFraction(toOut * MineAir.TORCH_OXYGEN + 0.01, 16, 0) < MineAir.OUT_OXYGEN);
        assertEquals(0, MineAir.oxygenFraction(MineAir.maxDeficit(16) * 2, 16, 0), 1e-12);
        // 瓦斯把空气挤走
        assertEquals(0.21 * 0.8, MineAir.oxygenFraction(0, 16, 0.2), 1e-12);
        assertTrue(MineAir.BREATH_OXYGEN < MineAir.TORCH_OXYGEN / 5, "Breathing is very slow");
    }

    @Test
    void exchangeTable() {
        assertEquals(0, MineAir.exchangePerMinute(0, 0, 1, true, 1), 1e-12, "Sealed: nothing helps");
        assertEquals(0.05, MineAir.exchangePerMinute(1, 0, 1, false, 0), 1e-12, "One opening: 5%");
        assertEquals(0.10, MineAir.exchangePerMinute(2, 0, 1, false, 0), 1e-12, "Two at the same height just add up");
        double draught = MineAir.exchangePerMinute(2, 8, 1, false, 0);
        assertEquals(1 - 0.9 * 0.7, draught, 1e-12, "Two openings 8 apart: 30% on top of diffusion");
        assertTrue(MineAir.exchangePerMinute(2, 16, 1, false, 0) > draught, "A taller stack draws harder");
        assertTrue(MineAir.exchangePerMinute(2, 2, 1, false, 0) < draught);
        assertEquals(1 - 0.9 * 0.4, MineAir.exchangePerMinute(2, 0, 1, true, 0), 1e-12, "Furnace: 60%");
        assertEquals(0.05, MineAir.exchangePerMinute(1, 0, 1, true, 0), 1e-12, "A furnace needs a return airway");
        assertEquals(1 - 0.9 * 0.1, MineAir.exchangePerMinute(2, 8, 1, false, 1), 1e-12, "Fan: 90%");
        assertEquals(1 - 0.95 * 0.1, MineAir.exchangePerMinute(1, 0, 1, false, 1), 1e-12);
        // 单纯连通不等于有风：风只扫到四分之一的巷道
        assertEquals(1 - 0.9 * (1 - 0.3 * 0.25), MineAir.exchangePerMinute(2, 8, 0.25, false, 0), 1e-12);
        assertEquals(1 - 0.3, Math.pow(MineAir.keepPerSecond(0.3), 60), 1e-9);
    }

    @Test
    void firedampLimits() {
        assertFalse(MineAir.explosive(0.049));
        assertTrue(MineAir.explosive(0.05));
        assertTrue(MineAir.explosive(0.15));
        assertFalse(MineAir.explosive(0.151));
        assertEquals(0, MineAir.flameHeight(0.005));
        assertEquals(1, MineAir.flameHeight(0.02));
        assertEquals(2, MineAir.flameHeight(0.10));
        assertEquals(3, MineAir.flameHeight(0.20));
        double[] after = MineAir.afterdamp(10);
        assertEquals(3, after[0], 1e-12);
        assertEquals(7, after[1], 1e-12);
        assertEquals(1.5 * 3 + 2 * 7, after[2], 1e-12);
        assertTrue(MineAir.explosionPower(1) >= 2 && MineAir.explosionPower(1e6) <= 6);
        // 死巷道里的煤面：一个开口时瓦斯的平衡浓度进了爆炸限，两个不同高度的开口就安全
        int cells = 16, faces = 40;
        double perMinute = faces * MineAir.FIREDAMP_PER_FACE_MINUTE;
        double deadEnd = perMinute / MineAir.exchangePerMinute(1, 0, 1, false, 0) / (40.0 * cells);
        double through = perMinute / MineAir.exchangePerMinute(2, 8, 1, false, 0) / (40.0 * cells);
        assertTrue(MineAir.explosive(deadEnd), "Dead end settles at " + deadEnd);
        assertTrue(through < 0.02, "Through draught keeps it at " + through);
    }

    @Test
    void firedampReactionsBalance() {
        Mixture gas = Mixture.of(1500, MineSubstances.METHANE, 1).plus(TRTRSubstances.OXYGEN, 2);
        var result = MineSubstances.FIREDAMP_COMBUSTION.solve(gas);
        assertTrue(result.occurred());
        assertEquals(1, result.output().amountOf(TRTRSubstances.CARBON_DIOXIDE), 1e-9);
        assertEquals(2, result.output().amountOf(TRTRSubstances.WATER), 1e-9);
        assertEquals(2, MineSubstances.all().size());
    }

    @Test
    void fumesAndBirds() {
        assertEquals(0, MineAir.carbonMonoxideShare(0.21, false), 1e-12, "A torch in good air burns clean");
        assertEquals(0.1, MineAir.carbonMonoxideShare(0.21, true), 1e-12, "A big fire always smokes");
        assertEquals(0.5, MineAir.carbonMonoxideShare(0.12, true), 1e-12);
        assertTrue(MineAir.carbonMonoxideShare(0.15, false) > 0);
        double[] gases = MineAir.combustionGases(1, 0.5);
        // 0.5 份氧把碳烧成 CO、其余烧成 CO2：氧守恒
        assertEquals(1, gases[0] / 2 + gases[1], 1e-12);
        assertTrue(MineAir.birdFalls(0.175, 0, 0), "The bird drops before the torch dims");
        assertTrue(MineAir.birdFalls(0.21, 0.01, 0), "And at half the CO a miner would notice");
        assertFalse(MineAir.birdFalls(0.21, 0.005, 0.1));
        assertTrue(MineAir.blastFumes(2)[0] > 0);
    }

    @Test
    void seepage() {
        assertTrue(MineWater.belowWaterTable(40, 63, false));
        assertFalse(MineWater.belowWaterTable(70, 63, false));
        assertTrue(MineWater.belowWaterTable(70, 63, true), "Within 12 blocks of a lake or aquifer");
        assertEquals(40, MineWater.seepPerMinute(4, 0), 1e-12);
        assertEquals(80, MineWater.seepPerMinute(4, 16), 1e-12, "Deeper workings make more water");
        assertEquals(0, MineWater.seepPerMinute(0, 30), 1e-12);
        assertEquals(MineWater.MAX_INFLOW_MB_PER_MINUTE, MineWater.limited(1e9), 1e-12);
        assertTrue(MineWater.drains(40, 40), "An adit at floor level carries the water off");
        assertTrue(MineWater.drains(40, 38));
        assertFalse(MineWater.drains(36, 40), "A sump below the adit still fills");
        // 每分钟 6000 mB 正好是一台链泵的满速
        assertEquals(MechanicalPower.pump(8), MineWater.pumpWatts(6000, 8), 1e-9);
        assertEquals(MechanicalPower.pump(24) / 2, MineWater.pumpWatts(3000, 24), 1e-9);
        assertTrue(MineWater.pumpWatts(6000, 60) > MineWater.pumpWatts(6000, 8), "Deeper mines need more power");
    }
}
