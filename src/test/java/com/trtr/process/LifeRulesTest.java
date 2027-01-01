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
        var dry = SoilRules.Water.rainOnly(rain);
        var once = SoilRules.settle(rich, land, 33, dry);
        Soil daily = rich;
        Nutrients washed = Nutrients.NONE;
        for (long day = 4; day <= 33; day++) {
            var step = SoilRules.settle(daily, land, day, dry);
            daily = step.soil();
            washed = washed.plus(step.washed());
        }
        same(once.soil().store(), daily.store(), "a month at once or day by day");
        same(once.washed(), washed, "and the same into the river");
        var barren = SoilRules.settle(rich, Nutrients.NONE, 33, watered(rain, 1, Nutrients.NONE, 0, false, 0));
        same(rich.store(), barren.soil().store().plus(barren.washed()), "nothing lost on the way");
        assertTrue(barren.soil().fullN() < 1 && barren.reached().n() < barren.washed().n(), "most of it is down at the sea by now");

        var average = SoilRules.Water.rainOnly(day -> SoilRules.AVERAGE_RAIN);
        Soil wild = SoilRules.settle(SoilRules.BiomeClass.ORDINARY.initial().onDay(0), land, 400, average).soil();
        assertEquals(1, wild.n() / land.n(), 0.05, "the land keeps its own level");
        Soil cleared = SoilRules.BiomeClass.JUNGLE.initial().onDay(0);
        cleared = SoilRules.settle(cleared, cleared.store(), SoilRules.SEASON_DAYS, average).soil();
        assertTrue(cleared.n() < 0.75 * SoilRules.BiomeClass.JUNGLE.initial().n(), "a cleared jungle washes out in a season: " + cleared);
    }

    /** 浇着的地：每升水带来 each 和 salt 那么多，晒得 dries 倍快。 */
    private static SoilRules.Water watered(java.util.function.LongFunction<Double> rain, double dries, Nutrients each, double salt, boolean drained, double groundSalt) {
        return new SoilRules.Water(rain, dries, true, new SoilRules.Dose(each, 0, 0, salt), 1, drained, groundSalt);
    }

    /** 沙漠里用淡水浇，不开沟，五六季就泛白，先倒的是豆子，麦子、大麦撑得久；开了沟一直种得下去。进来的盐等于留下的加带走的，隔多久看一次都一样；海水几天就毁掉。 */
    @Test
    void saltComesWithTheWaterAndLeavesByTheDitch() {
        double desert = AirTemperature.drying(AirTemperature.meanK(2), AirTemperature.meanHumidity(0));
        Soil field = Soil.filled(90, 90, 90, 7).onDay(0);
        Nutrients land = field.store();
        long years = 7 * SoilRules.SEASON_DAYS;
        var closed = watered(day -> 0.0, desert, Nutrients.NONE, 0, false, SoilRules.ARID_GROUNDWATER);
        var ditched = watered(day -> 0.0, desert, Nutrients.NONE, 0, true, SoilRules.ARID_GROUNDWATER);
        Soil white = SoilRules.settle(field, land, years, closed).soil(), sweet = SoilRules.settle(field, land, years, ditched).soil();
        var wheat = CropNeeds.of("minecraft:wheat");
        var barley = CropNeeds.of("trtr:barley");
        var bean = CropNeeds.of("trtr:bean");
        assertTrue(white.conductivity() > SoilRules.SALINE_DS && sweet.conductivity() < 1.5, white.conductivity() + " dS/m without a ditch, " + sweet.conductivity() + " with one");
        assertTrue(SoilRules.saltFactor(white, bean) < SoilRules.saltFactor(white, wheat) && SoilRules.saltFactor(white, wheat) <= SoilRules.saltFactor(white, barley));
        assertEquals(1, SoilRules.saltFactor(sweet, wheat), 1e-9);
        assertEquals(field.ph(), white.ph(), 1e-9, "salt is not alkali");
        Strain waxy = Strain.COMMON.better(Strain.Trait.SALT).better(Strain.Trait.SALT);
        assertTrue(SoilRules.saltFactor(white, bean.of(waxy)) > SoilRules.saltFactor(white, bean), "the plant that stayed green was worth saving");
        assertEquals(waxy, Strain.parse(waxy.code()));

        // The ditch washes it out again; what came in is what is there and what ran off, at once or day by day.
        double litre = 0.01;
        var brackish = watered(day -> day % 5 == 0 ? 0.5 : 0.0, 1, new Nutrients(0.001, 0, 0), litre, true, 0);
        var once = SoilRules.settle(white.onDay(0), land, 30, brackish);
        Soil daily = white.onDay(0);
        double out = 0;
        for (long day = 1; day <= 30; day++) {
            var step = SoilRules.settle(daily, land, day, brackish);
            daily = step.soil();
            out += step.saltOut();
        }
        assertEquals(daily.salt(), once.soil().salt(), 1e-9);
        assertEquals(white.salt() + litre * SoilRules.demandL(brackish, 0, 30), daily.salt() + out, 1e-9, "no salt comes from nowhere");
        assertTrue(daily.salt() < white.salt());
        double sea = 0.7;
        Soil drowned = SoilRules.settle(field, land, 4, watered(day -> 0.0, 1, Nutrients.NONE, sea, false, 0)).soil();
        assertTrue(SoilRules.saltFactor(drowned, barley) < 0.6, "sea water: " + drowned.conductivity());
    }

    /** 肥施得一样足，麦子接着麦子越种越稀，隔一茬豆子就缓过来；冷地方喜凉的慢慢长，喜温的不长，雪原上什么都不长；啃到见土的草回得慢。 */
    @Test
    void theFieldRemembersWhatGrewThereAndTheColdSetsThePace() {
        var wheat = CropNeeds.of("minecraft:wheat");
        var bean = CropNeeds.of("trtr:bean");
        Soil same = Soil.filled(100, 100, 100, 6.8).onDay(0), turned = same;
        var still = SoilRules.Water.rainOnly(day -> 0.0);
        for (int crop = 1; crop <= 6; crop++) {
            var now = crop % 2 == 0 ? bean : wheat;
            same = SoilRules.harvest(SoilRules.settle(same, same.store(), crop * 2, still).soil(), wheat, Nutrients.NONE, 1);
            turned = SoilRules.harvest(SoilRules.settle(turned, turned.store(), crop * 2, still).soil(), now, Nutrients.NONE, 1);
        }
        assertTrue(SoilRules.yieldFactor(same, wheat) < 0.85 && SoilRules.yieldFactor(turned, wheat) > 0.95,
                SoilRules.yieldFactor(same, wheat) + " after wheat, " + SoilRules.yieldFactor(turned, wheat) + " after beans");
        assertEquals(1, SoilRules.healthFactor(same, bean), 1e-9, "the disease of wheat is nothing to beans");

        double taiga = AirTemperature.meanK(0.25), tundra = AirTemperature.meanK(0);
        var rice = CropNeeds.of("trtr:rice");
        assertEquals(1, SoilRules.warmthFactor(AirTemperature.meanK(0.8), wheat), 1e-9);
        double slow = SoilRules.warmthFactor(taiga, wheat);
        assertTrue(slow > 0.1 && slow < 0.5 && SoilRules.warmthFactor(taiga, rice) < 0.2 && SoilRules.warmthFactor(tundra, wheat) < 0.1, "taiga wheat " + slow);
        assertTrue(SoilRules.warmthFactor(taiga, wheat.of(Strain.COMMON.better(Strain.Trait.COLD))) > slow);

        double eased = Grazing.grown(Grazing.STUBBLE_KG, 1, 1, 2) - Grazing.STUBBLE_KG, bitten = Grazing.grown(Grazing.BARE_KG, 1, 1, 2) - Grazing.BARE_KG;
        assertTrue(eased > 2 * bitten, "two days' rest: " + eased + " from stubble, " + bitten + " from the roots");
        assertEquals(Grazing.grown(0.1, 0.8, 0.5, 6), Grazing.grown(Grazing.grown(0.1, 0.8, 0.5, 4), 0.8, 0.5, 2), 1e-12);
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
