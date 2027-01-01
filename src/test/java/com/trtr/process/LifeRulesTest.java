package com.trtr.process;

import com.trtr.crafting.KnappingPattern;
import com.trtr.process.SoilRules.Soil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/020：打制形状敲得出来，地、肥、粪、空气和食物的账各自对得上。 */
class LifeRulesTest {
    /** 只敲目标之外、已经露出边缘的格子，每种形状都要能从整块燧石敲到。 */
    @Test
    void everyKnappingShapeCanBeChippedFromTheEdge() {
        for (int shape : new int[] {KnappingPattern.BLADE, KnappingPattern.HAND_AXE, KnappingPattern.SPEAR_POINT,
                KnappingPattern.ARROWHEAD, KnappingPattern.SCRAPER}) {
            int mask = KnappingPattern.FULL;
            for (int pass = 0; pass < 25; pass++) {
                for (int cell = 0; cell < 25; cell++) {
                    if ((shape & (1 << cell)) == 0 && KnappingPattern.canChip(mask, cell)) mask &= ~(1 << cell);
                }
            }
            assertTrue(KnappingPattern.complete(mask, shape), "shape " + Integer.toBinaryString(shape));
            assertFalse(KnappingPattern.ruined(mask, shape));
        }
        assertFalse(KnappingPattern.canChip(KnappingPattern.FULL, 12), "not from the middle");
    }

    private static void same(Nutrients expected, Nutrients actual, String what) {
        assertEquals(expected.n(), actual.n(), 1e-9, what + ", nitrogen");
        assertEquals(expected.p(), actual.p(), 1e-9, what + ", phosphorus");
        assertEquals(expected.k(), actual.k(), 1e-9, what + ", potassium");
    }

    /** 隔一个月结一次和天天结一样；冲走的加上剩下的等于原来的加上天然回的；没开垦的地自己不走样，丛林的地一季就薄。 */
    @Test
    void theFieldLosesWhatTheRainCarriesHoweverSeldomAnybodyLooks() {
        Soil rich = Soil.filled(160, 120, 90, 6.5).onDay(3);
        java.util.function.LongFunction<Double> rain = day -> day % 4 == 0 ? 0.6 : 0.0;
        Nutrients land = SoilRules.BiomeClass.ORDINARY.initial().store();
        var once = SoilRules.settle(rich, land, 33, rain, false);
        Soil daily = rich;
        Nutrients washed = Nutrients.NONE;
        for (long day = 4; day <= 33; day++) {
            var step = SoilRules.settle(daily, land, day, rain, false);
            daily = step.soil();
            washed = washed.plus(step.washed());
        }
        same(once.soil().store(), daily.store(), "a month at once or day by day");
        same(once.washed(), washed, "and the same into the river");
        var barren = SoilRules.settle(rich, Nutrients.NONE, 33, rain, true);
        same(rich.store(), barren.soil().store().plus(barren.washed()), "nothing lost on the way");
        assertTrue(barren.soil().fullN() < 1 && barren.reached().n() < barren.washed().n(), "most of it is down at the sea by now");

        Soil wild = SoilRules.settle(SoilRules.BiomeClass.ORDINARY.initial().onDay(0), land, 400, day -> SoilRules.AVERAGE_RAIN, false).soil();
        assertEquals(1, wild.n() / land.n(), 0.05, "the land keeps its own level");
        Soil cleared = SoilRules.BiomeClass.JUNGLE.initial().onDay(0);
        cleared = SoilRules.settle(cleared, cleared.store(), SoilRules.SEASON_DAYS, day -> SoilRules.AVERAGE_RAIN, false).soil();
        assertTrue(cleared.n() < 0.75 * SoilRules.BiomeClass.JUNGLE.initial().n(), "a cleared jungle washes out in a season: " + cleared);
    }

    /** 化肥照成分折：同样的氮，硝酸铵和硫酸铵一样肥，酸的程度不同；粪按吃进去的出，零头留在槽里。 */
    @Test
    void fertilisersAreWorthWhatTheyAreMadeOf() {
        var nitrate = SoilRules.dose(com.trtr.chem.Mixture.of(293, com.trtr.chem.SynthesisSubstances.AMMONIUM_NITRATE, 1));
        var sulfate = SoilRules.dose(com.trtr.chem.Mixture.of(293, com.trtr.chem.SynthesisSubstances.AMMONIUM_SULFATE, 1));
        assertEquals(nitrate.nutrients().n(), sulfate.nutrients().n(), 1e-9);
        assertEquals(3, sulfate.base() / nitrate.base(), 1e-9, "the sulfate is three times as sour");
        Soil limed = SoilRules.apply(Soil.filled(50, 50, 50, 8.8), SoilRules.dose(LimeRules.limestone()));
        assertEquals(9, limed.ph(), 1e-9, "pH 4 to 9");
        assertEquals(0, SoilRules.harvest(Soil.filled(0, 0, 0, 6.5), CropNeeds.DEFAULT, new Nutrients(1, 1, 1), 1).n(), 1e-9);

        Nutrients eaten = PlantMatter.of("minecraft:hay_block").nutrients().plus(PlantMatter.of("trtr:plant_fiber").nutrients().times(40));
        int items = PlantMatter.dungItems(eaten);
        Nutrients each = PlantMatter.dungEach(eaten);
        Nutrients left = eaten.minus(each.times(items));
        assertTrue(items == 2 && left.n() >= 0 && left.p() >= 0 && left.k() >= 0, items + " loads of " + each + ", left " + left);
        assertTrue(PlantMatter.dungEach(PlantMatter.of("trtr:sugar_beet").nutrients().times(50)).k() > each.k(), "beet-fed dung is rich in potash");
    }

    /** 空气里的水汽不变，夜里返潮、午后发干；热带和沙漠的差别在晾东西上。 */
    @Test
    void theAirDriesByDayAndInTheDesert() {
        double plains = AirTemperature.meanK(0.8);
        double vapour = AirTemperature.meanHumidity(0.4) * AirTemperature.saturationPa(plains);
        double noon = AirTemperature.humidity(vapour, plains + 6), dawn = AirTemperature.humidity(vapour, plains - 6);
        assertTrue(noon < 0.5 && dawn > 0.9, "damp at dawn, dry after noon: " + dawn + ", " + noon);
        assertEquals(1, AirTemperature.drying(plains, AirTemperature.meanHumidity(0.4)), 1e-9);
        double desert = AirTemperature.meanK(2);
        assertTrue(AirTemperature.drying(desert, AirTemperature.meanHumidity(0)) > 3);
        assertEquals(1, AirTemperature.humidity(vapour, 275), 1e-9, "the air of a cold store is saturated");
        assertEquals(286.9, AirTemperature.wetBulbK(293.15, 0.5), 0.5, "20 °C at half humidity");
        // Meat keeps by the cold: the same rule from the jungle to the freezer, and a slow warming is the mean of its ends.
        assertTrue(Freshness.rate(300) > 2 && Freshness.rate(272) < 0.11 && Freshness.rate(340) == 0);
        double sum = 0;
        for (int i = 0; i < 1000; i++) sum += Freshness.rate(272 + (i + 0.5) * 21 / 1000);
        assertEquals(sum / 1000, Freshness.meanRate(272, 293), 1e-4);
        double stepped = 275;
        for (int i = 0; i < 3600; i++) stepped = Refrigeration.roomStep(stepped, 0, Refrigeration.leakWatts(30, 10, stepped, 293), 10, 0);
        assertEquals(stepped, Refrigeration.warmedK(275, 293, 30, 10, 10 * Refrigeration.ROOM_HEAT_CAPACITY, 3600), 0.01, "an hour at once or second by second");
    }
}
