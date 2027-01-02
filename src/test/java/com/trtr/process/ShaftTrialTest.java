package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Mixture;
import com.trtr.process.BloomeryTrial.Plan;
import com.trtr.process.BloomeryTrial.State;
import org.junit.jupiter.api.Test;

/** 块炼炉和锅炉的试算说的，照着真开一遍都兑现。 */
class ShaftTrialTest {
    private static final int HEIGHT = 4;
    private static final FurnaceParams PARAMS = BloomeryRules.hearth(FurnaceParams.builder().body(8 * FurnaceParams.WALL_BODY_J_PER_K)).build();

    private static ShaftFurnace burden(int layers, int charcoal, int ore) {
        ShaftFurnace shaft = new ShaftFurnace();
        for (int layer = 0; layer < layers; layer++) {
            for (int i = 0; i < charcoal; i++) assertTrue(shaft.charge(FurnaceFuel.CHARCOAL.made(), HEIGHT));
            for (int i = 0; i < ore; i++) assertTrue(shaft.charge(BloomeryRules.richHematite(), HEIGHT, 1));
        }
        return shaft;
    }

    private static FurnaceModel at(double kelvin) {
        FurnaceModel model = new FurnaceModel();
        model.startAt(kelvin);
        return model;
    }

    /** 真开一炉：每五秒压一下风箱，渣到七成就放，到火灭或者料走完。返回用了几秒。 */
    private static int smelt(FurnaceModel model, ShaftFurnace shaft, int bellows) {
        shaft.beforeStep(model);
        model.ignite();
        int second = 0;
        for (; model.isLit() && shaft.layerCount() > 0; second++) {
            if (second % 5 == 0) for (int k = 0; k < bellows; k++) shaft.pump(k);
            shaft.second(model, PARAMS);
            if (shaft.slagLevel() >= BloomeryTrial.TAP_AT && model.temperature() > BloomeryRules.SLAG_FREEZE_K) {
                shaft.tapSlag();
                shaft.tapMelt();
            }
        }
        return second;
    }

    @Test
    void theBloomeryDeliversWhatTheTrialPromised() {
        // A hot furnace, one of charcoal to one of ore: wrought iron, and the trial does not touch the furnace it is asked about.
        ShaftFurnace even = burden(12, 1, 1);
        FurnaceModel hot = at(1400);
        Plan plan = BloomeryTrial.plan(hot, even, PARAMS, 1, HEIGHT);
        assertEquals(State.GOOD, plan.state(), plan.toString());
        assertEquals(12, even.layerCount());
        int seconds = smelt(hot, even, 1);
        assertEquals(plan.seconds(), seconds);
        assertEquals(plan.ironMol(), even.bloomIronMol(), 1e-9);
        assertEquals(plan.outcome(), even.outcome());
        assertTrue(plan.taps() > 0 && plan.firstTap() > 0 && plan.firstTap() < seconds, plan.toString());

        // Twice the ore freezes, three bellows on twice the charcoal run to pig iron, a cold start drops its first layers into a cold hearth.
        assertEquals(State.COLD, BloomeryTrial.plan(at(1400), burden(10, 1, 2), PARAMS, 1, HEIGHT).state());
        assertEquals(State.CAST, BloomeryTrial.plan(at(1400), burden(10, 2, 1), PARAMS, 3, HEIGHT).state());
        Plan cold = BloomeryTrial.plan(at(293), even = burden(12, 1, 1), PARAMS, 1, HEIGHT);
        assertTrue(cold.chilled() > plan.chilled(), cold.toString());

        // Warming up: what it asks for is enough and one piece less is not.
        Plan warming = BloomeryTrial.plan(at(293), burden(1, 1, 0), PARAMS, 1, HEIGHT);
        assertEquals(State.HEATING, warming.state());
        assertTrue(warming.charcoal() > 0, warming.toString());
        ShaftFurnace enough = burden(1, 1, 0), short1 = burden(1, 1, 0);
        for (int i = 0; i < warming.charcoal(); i++) enough.charge(FurnaceFuel.CHARCOAL.made(), HEIGHT);
        for (int i = 0; i < warming.charcoal() - 1; i++) short1.charge(FurnaceFuel.CHARCOAL.made(), HEIGHT);
        assertEquals(0, BloomeryTrial.plan(at(293), enough, PARAMS, 1, HEIGHT).charcoal());
        assertEquals(1, BloomeryTrial.plan(at(293), short1, PARAMS, 1, HEIGHT).charcoal());

        // Ore laid on with no charcoal under it: the fire goes out with the ore still in the shaft, unless one more piece goes on.
        ShaftFurnace bare = burden(11, 1, 1);
        for (int i = 0; i < 3; i++) bare.charge(BloomeryRules.richHematite(), HEIGHT, 1);
        Plan hungry = BloomeryTrial.plan(at(1400), bare, PARAMS, 1, HEIGHT);
        assertTrue(hungry.charcoal() > 0, hungry.toString());
        smelt(at(1400), even = bare.copy(), 1);
        assertTrue(even.layerCount() > 0, "left hanging without it");
        for (int i = 0; i < hungry.charcoal(); i++) bare.charge(FurnaceFuel.CHARCOAL.made(), HEIGHT);
        smelt(at(1400), bare, 1);
        assertEquals(0, bare.layerCount());
    }

    private static BlastHearth furnace(Mixture coke, Mixture stone, int bed, int ore, int cokes, int stones) {
        BlastHearth hearth = new BlastHearth();
        for (int i = 0; i < bed; i++) hearth.charge(coke, 1, 1e6);
        for (int i = 0; i < ore; i++) hearth.charge(BlastFurnaceRules.standardOre(), 0, 1e6);
        for (int i = 0; i < cokes; i++) hearth.charge(coke, 1, 1e6);
        for (int i = 0; i < stones; i++) hearth.charge(stone, 2, 1e6);
        return hearth;
    }

    /** 高炉：底焦差几块、上面这批差几块焦几块石灰石，添够就行，少一块就不行；说出多少铁、多久烘透，照着真吹一炉就是多少。 */
    @Test
    void theBlastFurnaceIsToldWhatItLacksAndWhatItWillGive() {
        Mixture coke = FurnaceFuel.COKE.made(), stone = LimeRules.limestone();
        BlastTrial.Setup setup = new BlastTrial.Setup(1, 293, 7, 120 * FurnaceParams.WALL_BODY_J_PER_K, 293);
        int bed = 4 + BlastTrial.plan(furnace(coke, stone, 4, 0, 0, 0), setup, coke, stone).bed();
        assertTrue(bed > 4, "four pieces do not heat the hearth");
        assertEquals(0, BlastTrial.plan(furnace(coke, stone, bed, 0, 0, 0), setup, coke, stone).bed());
        assertEquals(1, BlastTrial.plan(furnace(coke, stone, bed - 1, 0, 0, 0), setup, coke, stone).bed());

        int laid = Math.max(20, bed + 2);
        BlastTrial.Plan bare = BlastTrial.plan(furnace(coke, stone, laid, 2, 0, 0), setup, coke, stone);
        assertTrue(bare.coke() > 1 && bare.flux() > 0 && !bare.tooBasic(), bare.toString());
        BlastHearth right = furnace(coke, stone, laid, 2, bare.coke(), bare.flux());
        BlastTrial.Plan plan = BlastTrial.plan(right, setup, coke, stone);
        assertEquals(0, plan.coke() + plan.flux(), plan.toString());
        assertEquals(BlastFurnaceRules.State.RUNNING, plan.top());
        assertEquals(1, BlastTrial.plan(furnace(coke, stone, laid, 2, bare.coke() - 1, bare.flux()), setup, coke, stone).coke());
        assertTrue(BlastTrial.plan(furnace(coke, stone, laid, 2, bare.coke(), 12), setup, coke, stone).tooBasic());

        right.ignite();
        int warm = -1, second = 0;
        for (; !right.column().isEmpty() && second < 5000; second++) {
            right.second(1, 293, 7, setup.bodyJoulesPerK(), 293);
            if (warm < 0 && right.blown()) warm = second + 1;
        }
        assertEquals(plan.warm(), warm);
        assertEquals(plan.ironMol(), right.ironMol(), 1e-9);
    }

    /** 锅炉：说水还够多久，照那样烧到那时正好干；没有安全阀、机器忽然停下就炸，有就不炸。 */
    @Test
    void theBoilerRunsDryWhenTheTrialSaidItWould() {
        SteamRules.Boiler boiler = new SteamRules.Boiler(SteamRules.BoilerTier.COPPER);
        boiler.addWater(18_000, true);
        for (int i = 0; i < 60; i++) boiler.addFuel(FurnaceFuel.COAL);
        boiler.ignite();
        for (int i = 0; i < 60; i++) {
            boiler.step();
            boiler.draw(SteamRules.Engine.ATMOSPHERIC, 1);
        }
        BoilerTrial.Plan plan = BoilerTrial.plan(boiler, 293, false, true);
        assertTrue(plan.dry() > 30 && plan.steam() <= 1 && plan.failure() == SteamRules.Failure.DRY, plan.toString());
        assertEquals(-1, BoilerTrial.plan(boiler, 293, true, true).dry(), "a feed pump keeps up");
        assertEquals(SteamRules.Failure.OVERPRESSURE, BoilerTrial.plan(boiler, 293, false, false).failure(), "no valve, and the engine stops");
        int seconds = 0;
        for (; boiler.waterMb() > 1e-6; seconds++) {
            boiler.step();
            boiler.draw(SteamRules.Engine.ATMOSPHERIC, 1);
        }
        assertEquals(plan.dry(), seconds, 2);
    }

    /** 风机吹着炉排：煤还烧多久，试算的说法和真的一秒一秒吹着烧出来的一样；忘了风机，就会说得长。 */
    @Test
    void theBoilerBurnsOutWhenTheTrialSaidItWouldWithAFanUnderIt() {
        SteamRules.Boiler boiler = new SteamRules.Boiler(SteamRules.BoilerTier.STEEL);
        boiler.setSafetyValve(true);
        boiler.addWater(SteamRules.WATER_CAPACITY_MB, true);
        for (int i = 0; i < 90; i++) boiler.addFuel(FurnaceFuel.COAL);
        boiler.ignite();
        Runnable second = () -> {
            boiler.blow(6.4);
            boiler.step();
            for (int k = 0; k < 3; k++) boiler.draw(SteamRules.Engine.HIGH_PRESSURE, 1); // more than the chimney alone could keep up with
            boiler.addWater(SteamRules.WATER_CAPACITY_MB - boiler.waterMb(), true, boiler.waterK());
        };
        for (int i = 0; i < 90; i++) second.run();
        SteamRules.Boiler still = boiler.copy();
        still.recallDraught(0);
        BoilerTrial.Plan plan = BoilerTrial.plan(boiler, 293, true, true), forgetful = BoilerTrial.plan(still, 293, true, true);
        int seconds = 0;
        for (; boiler.lit() && seconds < BoilerTrial.HORIZON; seconds++) second.run();
        assertEquals(seconds, plan.out(), 2, plan.toString());
        assertTrue(plan.out() > 60 && forgetful.out() > 1.1 * plan.out(), "The fan eats the coal faster: " + plan.out() + " against " + forgetful.out());
    }
}
