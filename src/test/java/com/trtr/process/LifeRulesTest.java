package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.trtr.crafting.KnappingPattern;
import com.trtr.process.SoilRules.Applied;
import com.trtr.process.SoilRules.Fertilizer;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.TanningRules.Hide;
import com.trtr.process.TanningRules.Liquor;
import org.junit.jupiter.api.Test;

/** docs/020 的参考值表逐张对应的断言。 */
class LifeRulesTest {
    private static final double EPS = 1e-9;
    private static final Needs WHEAT = CropNeeds.of("minecraft:wheat");

    private static Soil soil(double n, double p, double k, double ph) {
        return new Soil(n, p, k, ph, 1, false, SoilRules.NOT_FALLOW);
    }

    // ---------------- 打制形状 ----------------

    @Test
    void everyKnappingShapeCanBeChippedFromTheEdge() {
        int[] shapes = {KnappingPattern.BLADE, KnappingPattern.HAND_AXE, KnappingPattern.SPEAR_POINT,
                KnappingPattern.ARROWHEAD, KnappingPattern.SCRAPER};
        for (int shape : shapes) {
            assertTrue(KnappingPattern.reachable(shape), "shape " + Integer.toBinaryString(shape));
            assertFalse(KnappingPattern.ruined(KnappingPattern.FULL, shape));
            assertTrue(KnappingPattern.complete(shape, shape));
        }
        assertEquals(5, java.util.Arrays.stream(shapes).distinct().count(), "shapes must differ");
    }

    @Test
    void chippingIntoTheShapeRuinsItAndBladeRulesAreUnchanged() {
        int centre = 2 * KnappingPattern.SIZE + 2;
        int damaged = KnappingPattern.FULL & ~(1 << centre);
        assertTrue(KnappingPattern.ruined(damaged, KnappingPattern.HAND_AXE));
        assertTrue(KnappingPattern.ruined(damaged));
        assertEquals(KnappingPattern.ruined(KnappingPattern.FULL), KnappingPattern.ruined(KnappingPattern.FULL, KnappingPattern.BLADE));
        // 手斧留料最多，箭镞最少
        assertTrue(KnappingPattern.offcuts(KnappingPattern.HAND_AXE) < KnappingPattern.offcuts(KnappingPattern.BLADE));
        assertTrue(KnappingPattern.offcuts(KnappingPattern.ARROWHEAD) > KnappingPattern.offcuts(KnappingPattern.SPEAR_POINT));
    }

    // ---------------- 石器 ----------------

    // ---------------- 新鲜度 ----------------

    @Test
    void spoilageIsEvaluatedFromTheMadeDay() {
        assertFalse(Freshness.spoiled(Freshness.Kind.FRESH, 10, 13), "保质期最后一天还能吃");
        assertTrue(Freshness.spoiled(Freshness.Kind.FRESH, 10, 14));
        assertEquals(2, Freshness.daysLeft(Freshness.Kind.FRESH, 10, 11));
        assertEquals(0, Freshness.daysLeft(Freshness.Kind.FRESH, 10, 99));
        assertFalse(Freshness.spoiled(Freshness.Kind.SALTED, 10, 130));
        assertTrue(Freshness.spoiled(Freshness.Kind.SALTED, 10, 131));
        assertFalse(Freshness.spoiled(Freshness.Kind.FRESH, Freshness.UNSTAMPED, 1000), "没有记录的不算坏");
        assertFalse(Freshness.spoiled(Freshness.Kind.FRESH, 10, 2), "时间往回拨不会让食物变坏");
        assertEquals(0, Freshness.day(23999));
        assertEquals(1, Freshness.day(24000));
    }

    @Test
    void rackPausesInRainAndSmokesOnlyOverFire() {
        assertEquals(2, Freshness.rackStep(1, false, false));
        assertEquals(3, Freshness.rackStep(2, false, false));
        assertEquals(1, Freshness.rackStep(1, true, false), "淋雨不前进");
        assertEquals(2, Freshness.rackStep(2, false, true), "泡水不前进");
        assertEquals(0, Freshness.rackStep(0, false, false));
        assertEquals(3, Freshness.rackStep(3, false, false));
        assertEquals(Freshness.Kind.SMOKED, Freshness.rackResult(true));
        assertEquals(Freshness.Kind.DRIED, Freshness.rackResult(false));
    }

    // ---------------- 饮食 ----------------

    @Test
    void dietBonusNeedsFourKindsInTheLastTen() {
        List<String> history = new ArrayList<>();
        for (String food : List.of("a", "a", "b", "c")) history = DietRules.eat(history, food);
        assertFalse(DietRules.varied(history), "三种不够");
        history = DietRules.eat(history, "d");
        assertTrue(DietRules.varied(history));
        for (int i = 0; i < 10; i++) history = DietRules.eat(history, "a");
        assertEquals(DietRules.HISTORY, history.size());
        assertFalse(DietRules.varied(history), "只看最近 10 次");
        assertEquals(1, DietRules.kinds(history));
    }

    // ---------------- 土壤 ----------------

    @Test
    void yieldIsTheMinimumFactorTimesPh() {
        // 小麦：中/中/低 = 50/50/25
        assertEquals(1.0, SoilRules.yieldFactor(soil(80, 80, 80, 6.8), WHEAT), EPS);
        assertEquals(0.5, SoilRules.yieldFactor(soil(25, 80, 80, 6.8), WHEAT), EPS, "氮是短板");
        assertEquals(0.2, SoilRules.yieldFactor(soil(80, 10, 80, 6.8), WHEAT), EPS, "磷是短板");
        assertEquals(0.4, SoilRules.yieldFactor(soil(80, 80, 10, 6.8), WHEAT), EPS, "钾是短板");
        assertEquals(0.0, SoilRules.yieldFactor(soil(0, 80, 80, 6.8), WHEAT), EPS);
        assertEquals(1.0, SoilRules.satisfaction(120, 50), EPS, "满足度封顶 1");
    }

    @Test
    void phOutsideTheCropRangeCutsYield() {
        assertEquals(1.0, SoilRules.phFactor(6.0, 6, 7.5), EPS);
        assertEquals(1.0, SoilRules.phFactor(7.5, 6, 7.5), EPS);
        assertEquals(0.5, SoilRules.phFactor(5.25, 6, 7.5), EPS);
        assertEquals(0.0, SoilRules.phFactor(4.0, 6, 7.5), EPS);
        assertEquals(0.5, SoilRules.yieldFactor(soil(80, 80, 80, 8.25), WHEAT), EPS);
    }

    @Test
    void legumeRotationAndFallowRestoreNitrogen() {
        Soil tired = soil(20, 60, 60, 6.8);
        Soil afterBeans = SoilRules.harvest(tired, CropNeeds.of("trtr:bean"), 0);
        assertEquals(35, afterBeans.n(), EPS, "豆类不耗 N 反而 +15");
        assertEquals(46, afterBeans.p(), EPS);
        // 休耕：每季 N +8，按整季算
        Soil resting = tired.withFallowSince(10);
        assertEquals(20, SoilRules.plant(resting, 10 + SoilRules.SEASON_DAYS - 1).n(), EPS, "不满一季不算");
        assertEquals(28, SoilRules.plant(resting, 10 + SoilRules.SEASON_DAYS).n(), EPS);
        assertEquals(44, SoilRules.plant(resting, 10 + 3 * SoilRules.SEASON_DAYS).n(), EPS);
        assertEquals(SoilRules.NOT_FALLOW, SoilRules.plant(resting, 30).fallowSince(), "种下后休耕结束");
        assertEquals(tired, SoilRules.plant(tired, 999), "没在休耕的地种下去不变");
    }

    @Test
    void slashAndBurnWorksOnce() {
        Soil base = soil(20, 20, 20, 6.0);
        Soil burned = SoilRules.slashAndBurn(base).soil();
        assertEquals(50, burned.k(), EPS);
        assertEquals(30, burned.p(), EPS);
        assertEquals(6.5, burned.ph(), EPS);
        assertEquals(20, burned.n(), EPS);
        assertEquals(burned, SoilRules.slashAndBurn(burned).soil(), "一次性");
    }

    @Test
    void gypsumOnlyPullsAlkalineSoilTowardsNeutral() {
        assertEquals(6.5, SoilRules.apply(soil(50, 50, 50, 6.5), Fertilizer.GYPSUM).soil().ph(), EPS);
        assertEquals(8.0, SoilRules.apply(soil(50, 50, 50, 8.5), Fertilizer.GYPSUM).soil().ph(), EPS);
        assertEquals(7.5, SoilRules.apply(soil(50, 50, 50, 7.7), Fertilizer.GYPSUM).soil().ph(), EPS);
    }

    @Test
    void ammoniumSulfateAcidifiesUntilLimed() {
        Soil field = soil(10, 80, 80, 6.2);
        for (int i = 0; i < 2; i++) field = SoilRules.apply(field, Fertilizer.AMMONIUM_SULFATE).soil();
        assertEquals(5.4, field.ph(), EPS);
        assertTrue(SoilRules.yieldFactor(field, WHEAT) < 1, "硫酸铵用多了土壤变酸");
        field = SoilRules.apply(field, Fertilizer.LIME).soil();
        assertEquals(1.0, SoilRules.yieldFactor(field, WHEAT), EPS, "配石灰");
    }

    @Test
    void excessOverOneHundredOverflows() {
        Applied applied = SoilRules.apply(soil(80, 50, 50, 6.5), Fertilizer.SYNTHETIC_NITROGEN);
        assertEquals(100, applied.soil().n(), EPS);
        assertEquals(40, applied.overflowN(), EPS);
        assertEquals(40, applied.overflow(), EPS);
        assertEquals(0, SoilRules.apply(soil(10, 50, 50, 6.5), Fertilizer.SYNTHETIC_NITROGEN).overflow(), EPS);
        assertEquals(9, SoilRules.apply(soil(50, 50, 50, 8.8), Fertilizer.LIME).soil().ph(), EPS, "pH 4～9");
        assertEquals(0, SoilRules.harvest(soil(5, 5, 5, 6.5), CropNeeds.DEFAULT, 0).n(), EPS, "含量不为负");
    }

    @Test
    void yieldScalesWholeDrops() {
        assertEquals(3, SoilRules.scaledCount(3, 1.0, 0.99));
        assertEquals(0, SoilRules.scaledCount(3, 0.0, 0.0));
        assertEquals(1, SoilRules.scaledCount(3, 0.5, 0.9), "1.5 → 小数部分没摇中");
        assertEquals(2, SoilRules.scaledCount(3, 0.5, 0.1), "1.5 → 摇中进位");
        assertEquals(3, SoilRules.scaledCount(3, 7.0, 0.5), "系数封顶 1");
    }

    // ---------------- 制革 ----------------

    @Test
    void tanningDurationsAndOrder() {
        assertEquals(3, Liquor.LIME.days());
        assertEquals(10, Liquor.BARK.days());
        assertEquals(1, Liquor.ALUM.days());
        long day = TanningRules.TICKS_PER_DAY;
        assertEquals(Hide.SCRAPED, TanningRules.result(Liquor.LIME, Hide.SCRAPED, 3 * day - 1), "不够三天取出来还是生皮");
        assertEquals(Hide.LIMED, TanningRules.result(Liquor.LIME, Hide.SCRAPED, 3 * day));
        assertEquals(Hide.DELIMED, TanningRules.result(Liquor.WATER, Hide.LIMED, 0), "清水脱灰不用等");
        assertEquals(Hide.DELIMED, TanningRules.result(Liquor.BARK, Hide.DELIMED, 10 * day - 1));
        assertEquals(Hide.TANNED, TanningRules.result(Liquor.BARK, Hide.DELIMED, 10 * day));
        assertEquals(Hide.TAWED, TanningRules.result(Liquor.ALUM, Hide.DELIMED, day));
        assertFalse(TanningRules.accepts(Liquor.BARK, Hide.SCRAPED), "没浸灰脱毛的皮不能直接鞣");
        assertFalse(TanningRules.accepts(Liquor.LIME, Hide.LIMED));
        assertFalse(TanningRules.accepts(Liquor.NONE, Hide.SCRAPED));
        assertEquals(3, TanningRules.TANNED_DURABILITY_FACTOR);
    }

    // ---------------- 防护 ----------------
}
