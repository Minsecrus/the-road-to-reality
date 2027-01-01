package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 分馏（docs/038）：裸甑分不开沸点相近的油，柱子分得开；不挥发的留在釜底；对任何油成立。 */
class FractionationTest {
    /** 两种只在测试里用的油，沸点差 30 K（苯和甲苯的差距），和一种不挥发的釜底残渣。 */
    private static final Substance LIGHT = Oils.register(
            TRTRSubstances.defineIfAbsent("test_light_oil", "C6H6", 279, 353, 0xcccccc, 0.88));
    private static final Substance CLOSE = Oils.register(
            TRTRSubstances.defineIfAbsent("test_close_oil", "C7H8", 178, 383, 0xcccccc, 0.87));
    private static final Substance BOTTOMS = Oils.register(
            TRTRSubstances.defineIfAbsent("test_bottoms", "C18H12", 373, Double.NaN, 0x111111, 1.3));

    /** 一秒里火给甑的热：火温减锅温，乘锅底接火的本事。 */
    private static double heat(double fireK, Solution pot) {
        return Math.max(0, 120 * (fireK - pot.temperatureK()));
    }

    private static Solution pot() {
        return Oils.of(Mixture.of(600, LIGHT, 10).plus(CLOSE, 10).plus(BOTTOMS, 10).atTemperature(360));
    }

    private static Mixture distilAll(int plates) {
        Solution pot = pot();
        Mixture vapour = Mixture.empty(Heat.AMBIENT_K);
        for (int second = 0; second < 600; second++) {
            Fractionation.Step step = Fractionation.step(pot, heat(800, pot), 2500, plates);
            pot = step.pot();
            Mixture out = step.vapour();
            if (!out.isEmpty() && out.amountOf(LIGHT) < 1e-9) {
                return vapour; // 切点换了：轻油的接收瓶到此为止
            }
            vapour = vapour.plusAll(out);
            if (out.isEmpty() && pot.solutes().amountOf(LIGHT) < 1e-9 && pot.solutes().amountOf(CLOSE) < 1e-9) {
                return vapour; // 挥发的都蒸完了
            }
        }
        return vapour;
    }

    @Test
    void potSmearsCloseBoilersAndColumnCutsThem() {
        Mixture pot = distilAll(Fractionation.plates(0));
        double potPurity = pot.purityOf(LIGHT);
        assertTrue(potPurity < 0.9, "裸甑的轻油馏分应当混着近沸点的油，实为 " + potPurity);
        Mixture column = distilAll(Fractionation.plates(3));
        assertTrue(column.purityOf(LIGHT) > 0.99, "三节柱的轻油馏分应当切得开，实为 " + column.purityOf(LIGHT));
        // 回流的代价：柱子出料慢。
        assertTrue(Fractionation.productFraction(Fractionation.plates(3)) < Fractionation.productFraction(1));
    }

    @Test
    void bottomsNeverLeaveThePot() {
        Solution pot = pot();
        for (int second = 0; second < 1200; second++) {
            Fractionation.Step step = Fractionation.step(pot, heat(800, pot), 2500, Fractionation.plates(3));
            pot = step.pot();
            assertEquals(0, step.vapour().amountOf(BOTTOMS), 1e-9);
        }
        assertEquals(10, pot.solutes().amountOf(BOTTOMS), 1e-6, "不挥发的油应当全部留在釜底");
        assertTrue(pot.solutes().amountOf(LIGHT) < 1e-6, "挥发的油应当蒸完");
    }

    @Test
    void waterStillDistilsAsBefore() {
        Solution brine = Solution.of(1000, Mixture.of(Heat.AMBIENT_K, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 1), Heat.AMBIENT_K);
        Fractionation.Step heated = Fractionation.step(brine.atTemperature(380), 5e4, 2500, 1);
        Distillation.Step plain = Distillation.step(brine.atTemperature(380), 5e4, 2500);
        assertEquals(plain.vapour().amountOf(TRTRSubstances.WATER), heated.vapour().amountOf(TRTRSubstances.WATER), 1e-9,
                "切点不是油时与 Distillation 完全一致");
    }
}
