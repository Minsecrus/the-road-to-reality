package com.trtr.process;

import com.trtr.chem.Fats;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Substance;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/020：磨出来、筛出来的还是那些麦子；树割得太勤就干、就死，歇着就缓过来；关死的玻璃房又热又潮。 */
class LandToTableTest {
    /** 一百件麦子磨成全麦粉、过筛，白面、次粉、麸皮加上筛箱里的零头，重量和氮磷钾一点不差。 */
    @Test
    void milledAndBoltedWheatIsStillTheWheat() {
        PlantMatter.Matter wheat = PlantMatter.of("minecraft:wheat");
        PlantMatter.Matter meal = PlantMatter.of(Milling.MEAL);
        assertEquals(wheat.kg(), meal.kg(), 1e-12, "ground whole, nothing lost");
        assertEquals(wheat.nutrients(), meal.nutrients());
        double each = PlantMatter.of(Milling.Fraction.FLOUR.item()).kg();
        Milling.Pools pools = Milling.Pools.empty();
        int[] got = new int[Milling.Fraction.values().length];
        for (int batch = 0; batch < 25; batch++) {
            int[] out = pools.sift(4 * meal.kg(), each);
            for (int i = 0; i < out.length; i++) got[i] += out[i];
        }
        double kg = 0;
        Nutrients sum = Nutrients.NONE;
        for (Milling.Fraction fraction : Milling.Fraction.values()) {
            PlantMatter.Matter part = PlantMatter.of(fraction.item());
            double held = got[fraction.ordinal()] * part.kg() + pools.kg()[fraction.ordinal()];
            kg += held;
            sum = sum.plus(part.nutrients().times(held / part.kg()));
        }
        assertEquals(100 * meal.kg(), kg, 1e-9, "weight");
        Nutrients whole = meal.nutrients().times(100);
        assertEquals(whole.n(), sum.n(), 1e-9, "nitrogen");
        assertEquals(whole.p(), sum.p(), 1e-9, "phosphorus");
        assertEquals(whole.k(), sum.k(), 1e-9, "potassium");
        // White flour is the poorer for being white: the bran holds more phosphorus per measure than the flour.
        assertTrue(PlantMatter.of(Milling.Fraction.BRAN.item()).nutrients().p() > 5 * PlantMatter.of(Milling.Fraction.FLOUR.item()).nutrients().p());
    }

    /** 一刀接一刀：天天割割干了树，隔几天割一刀活得好好的；死皮的树歇着会缓过来；一次补上几年和一天天过的一样。 */
    @Test
    void aTreeTappedTooOftenDiesAndOneRestedRecovers() {
        for (Tapping.Kind kind : Tapping.Kind.values()) {
            int fit = kind == Tapping.Kind.RESIN ? 7 : 3;
            Tapping.Tree greedy = Tapping.Tree.FRESH, steady = Tapping.Tree.FRESH;
            double greedyGot = 0, steadyGot = 0;
            long now = 0;
            for (int day = 0; day < 365 * 6; day++) {
                now += (long) Tapping.DAY_TICKS;
                Tapping.Cut daily = Tapping.cut(kind, greedy, now, 40, 1);
                greedy = daily.after();
                greedyGot += daily.amount();
                if (day % fit == 0) {
                    Tapping.Cut cut = Tapping.cut(kind, steady, now, 40, 1);
                    steady = cut.after();
                    steadyGot += cut.amount();
                }
            }
            assertTrue(greedy.settle(kind, now).dry(), kind + ": tapped every day the panel goes dry");
            assertFalse(steady.settle(kind, now).dry(), kind + ": tapped at a fair interval it keeps running");
            assertTrue(steadyGot > greedyGot, kind + ": over six years the steady tapper gets more");

            // Rested, the panel comes back, and a long absence is settled the same as day by day.
            Tapping.Tree rested = greedy.settle(kind, now);
            Tapping.Tree once = rested.settle(kind, now + (long) (3 * Tapping.YEAR_TICKS));
            Tapping.Tree stepwise = rested;
            for (int day = 1; day <= 3 * 365; day++) stepwise = stepwise.settle(kind, now + (long) (day * Tapping.YEAR_TICKS / 365));
            if (!rested.dead()) assertFalse(once.dry(), kind + ": three years' rest and it runs again");
            assertEquals(once.vigour(), stepwise.settle(kind, now + (long) (3 * Tapping.YEAR_TICKS)).vigour(), 1e-9, kind + ": away or at home");
            assertEquals(once.reserve(), stepwise.settle(kind, now + (long) (3 * Tapping.YEAR_TICKS)).reserve(), 1e-9, kind + ": away or at home");
        }
        // Cut to death: the tree gives nothing any more.
        Tapping.Tree tree = Tapping.Tree.FRESH;
        for (int cut = 0; cut < 2000 && !tree.dead(); cut++) tree = Tapping.cut(Tapping.Kind.RESIN, tree, cut, 40, 1).after();
        assertTrue(tree.dead());
        assertEquals(0, Tapping.cut(Tapping.Kind.RESIN, tree, (long) (10 * Tapping.YEAR_TICKS), 40, 1).amount());
    }

    /** 玻璃房：关严了比外面热、比外面潮，开天窗凉下来也干下来；同一间屋子热不热看太阳。 */
    @Test
    void aShutGlasshouseIsWarmAndDampAndVentsCoolIt() {
        Glasshouse.House shut = Glasshouse.House.of(50, 25, 65, 0, 0, 0, 0);
        Glasshouse.House open = Glasshouse.House.of(50, 25, 65, 0, 0, 0, 4);
        double noon = Glasshouse.sun(6000, 0), night = Glasshouse.sun(18000, 0);
        assertTrue(shut.warmerK(noon, 0) > open.warmerK(noon, 0) && open.warmerK(noon, 0) > 0);
        assertEquals(0, shut.warmerK(night, 0), 1e-12, "no sun, no warmth");
        assertTrue(shut.warmerK(night, 500) > 0, "heating pipes warm it at night");
        assertTrue(shut.humidity(0.6) > open.humidity(0.6) && open.humidity(0.6) >= 0.6);
        assertTrue(Glasshouse.mouldFactor(shut.humidity(0.6)) < 1 && Glasshouse.mouldFactor(0.6) == 1);
        assertTrue(Glasshouse.carbonFactor(1, 0) < 1 && Glasshouse.carbonFactor(0, 0) == 1 && Glasshouse.carbonFactor(1, 0.05) > 1,
                "a shut house runs short of carbon dioxide, flue gas feeds it");
    }
    /** 酿缸：留着的酵母干净利落，野酵母在暖处叫杂菌抢了、在凉处赢；没烫的缸做出的奶酪看着好，吃了闹肚子；隔多久算都一样。 */
    @Test
    void theRightGermWinsWhenItStartsAheadAndTheCrockIsCool() {
        double warm = 293, cool = 285;
        Culture.Batch pitched = Culture.step(new Culture.Batch(Culture.PITCHED, Culture.SCALDED, 0), Culture.ALE, warm, 24 * 14);
        Culture.Batch wildWarm = Culture.step(new Culture.Batch(Culture.WILD, Culture.SCALDED, 0), Culture.ALE, warm, 24 * 14);
        Culture.Batch wildCool = Culture.step(new Culture.Batch(Culture.WILD, Culture.SCALDED, 0), Culture.ALE, cool, 24 * 30);
        assertTrue(pitched.finished() && !pitched.spoiled() && pitched.sickness() == 0, "pitched: " + pitched);
        assertTrue(wildWarm.spoiled(), "wild yeast in the warm loses to the germs: " + wildWarm);
        assertFalse(wildCool.spoiled(), "in a cool cellar it wins: " + wildCool);

        double milkInDirt = Math.log10(Math.pow(10, Culture.FRESH_MILK) + Math.pow(10, Culture.DIRTY));
        Culture.Batch clean = Culture.step(new Culture.Batch(Culture.PITCHED, Culture.FRESH_MILK, 0), Culture.CHEESE, warm, 48);
        Culture.Batch dirty = Culture.step(new Culture.Batch(Culture.PITCHED, milkInDirt, 0), Culture.CHEESE, warm, 48);
        assertTrue(clean.finished() && clean.sickness() == 0, "clean: " + clean);
        assertTrue(dirty.finished() && !dirty.spoiled() && dirty.sickness() > 0, "a dirty crock makes cheese that looks right and is not: " + dirty);

        Culture.Batch once = Culture.step(new Culture.Batch(Culture.WILD, 2, 0), Culture.ALE, warm, 100), often = new Culture.Batch(Culture.WILD, 2, 0);
        for (int hour = 0; hour < 100; hour++) often = Culture.step(often, Culture.ALE, warm, 1);
        assertEquals(once, often, "away or at home");
    }

    /** 鱼塘：喂肥了鱼多，肥过了头、天热、水不流就翻塘；流水撑得住；打空了按年头长回来，隔多久算都一样。 */
    @Test
    void aFedPondHoldsMoreFishUntilItRunsOutOfAir() {
        Fishery.Kind kind = Fishery.Kind.WARM;
        double summer = 300;
        double lean = Fishery.capacity(kind, summer, 0, false, 1), fed = Fishery.capacity(kind, summer, 40, false, 1);
        double rank = Fishery.capacity(kind, summer, PollutionRules.ALGAE_FULL, false, 1), flowing = Fishery.capacity(kind, summer, PollutionRules.ALGAE_FULL, true, 1);
        assertTrue(fed > 2 * lean, "fed " + fed + " against " + lean);
        assertEquals(0, rank, 1e-9, "too rich, too warm, too still: the pond turns over");
        assertTrue(flowing > lean, "running water carries its air");
        assertTrue(Fishery.oxygenSaturation(278) > Fishery.oxygenSaturation(303), "cold water holds more");

        double back = Fishery.grow(Fishery.FISH_KG, lean, 4, 1);
        assertTrue(back > 0.9 * lean, "four years and the stock is back: " + back);
        assertEquals(Fishery.grow(Fishery.grow(1, lean, 0.4, 1), lean, 0.6, 1), Fishery.grow(1, lean, 1, 1), 1e-9, "away or at home");
    }

    /** 油脂只有一本账：重量、体积、热量都从甘油三酯算，一件牛油点一盏灯正好一天，一副轴承正好抹得满，榨油不凭空长重量。 */
    @Test
    void oneMeasureOfFatIsOneLedger() {
        Mixture tallow = Mixture.of(Heat.AMBIENT_K, Fats.TRISTEARIN, Fats.ITEM_MOL);
        Mixture oil = Mixture.of(Heat.AMBIENT_K, Fats.TRIOLEIN, Fats.ITEM_MOL);
        // 重量由成分算，不另写一张表：一件在 0.2 kg 上下，和别的一件东西一个量级。
        double kg = tallow.totalMass() / 1000;
        assertEquals(0.223, kg, 0.005, "a lump of suet");
        // 发热量和食物里的脂肪是同一个数：每公斤 37 MJ，合每克九千卡。
        for (Substance fat : new Substance[] {Fats.TRISTEARIN, Fats.TRIPALMITIN, Fats.TRIOLEIN}) {
            Mixture one = Mixture.of(Heat.AMBIENT_K, fat, 1);
            assertEquals(37e6, Oils.joules(one) / (one.totalMass() / 1000), 1.5e6, fat.id());
        }
        // 一盏灯一件油，亮一整天；抹轴承一件正好一副（Oiling.OIL_MB 的五倍，够一串）。
        assertEquals(24, Fats.lampHours(tallow), 1.5, "a lamp burns a day");
        assertEquals(240, Fats.millilitres(tallow), 20, "a measure of fat in millilitres");
        assertTrue(Fats.millilitres(tallow) >= Oiling.OIL_MB, "enough to fill a bearing");
        // 榨油：十二件油籽含的油，和榨出来的一件一样多，不多出重量。
        double seedKg = com.trtr.life.Tallow.SEEDS_PER_FILL * 4 * 0.05;
        assertTrue(seedKg * Fats.SEED_OIL_SHARE >= oil.totalMass() / 1000, "the seeds hold at least what comes out");
        // 猪油比牛油软：熔点低，所以一块板油摸上去不一样。
        assertTrue(Fats.TRIPALMITIN.meltK() < Fats.TRISTEARIN.meltK() && Fats.TRIOLEIN.meltK() < 293, "lard is soft, oil is liquid");
        // 矿物油撑得开油膜，油脂不撑：分得出来，靠的是成分，不是物品是哪一件。
        assertFalse(Fats.mineral(tallow));
        assertTrue(Fats.mineral(Mixture.of(Heat.AMBIENT_K, Oils.HEXADECANE, 1)));
    }
}
