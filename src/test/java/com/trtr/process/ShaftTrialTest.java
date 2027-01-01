package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BlastFurnaceRules.Burden;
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

    /** 高炉：差几块焦、几块石灰石，添够就正常出铁，少一块就不行；一炉出多少铁和逐秒炼出来的一样。 */
    @Test
    void theBlastFurnaceIsToldWhatItsTopBatchLacks() {
        Mixture coke = FurnaceFuel.COKE.made(), stone = LimeRules.limestone(), none = Mixture.empty(293);
        List<Burden> column = new ArrayList<>(List.of(new Burden(none, coke.scaled(20), none)));
        column.add(new Burden(BlastFurnaceRules.standardOre().scaled(2), coke.scaled(3), none));
        BlastTrial.Plan lacking = BlastTrial.plan(column, 293, 7, 1, coke, stone, 400, 500);
        assertTrue(lacking.coke() > 1 && lacking.flux() > 0 && !lacking.tooBasic(), lacking.toString());
        Burden bare = new Burden(BlastFurnaceRules.standardOre().scaled(2), none, none);
        BlastTrial.Plan naked = BlastTrial.plan(List.of(bare), 293, 7, 1, coke, stone, 400, 500);
        assertEquals(lacking.coke() + 3, naked.coke(), "ore alone wants all of it");
        assertEquals(BlastFurnaceRules.State.RUNNING, BlastTrial.plan(List.of(new Burden(bare.ore(), coke.scaled(naked.coke()), stone.scaled(naked.flux()))), 293, 7, 1, coke, stone, 400, 500)
                .top().state());
        Burden short1 = new Burden(column.getLast().ore(), coke.scaled(3 + lacking.coke() - 1), stone.scaled(lacking.flux()));
        assertEquals(1, BlastTrial.plan(List.of(short1), 293, 7, 1, coke, stone, 400, 500).coke());
        Burden right = short1.plus(new Burden(none, coke, none));
        column.set(1, right);
        BlastTrial.Plan plan = BlastTrial.plan(column, 293, 7, 1, coke, stone, 400, 500);
        assertEquals(0, plan.coke() + plan.flux());
        assertEquals(BlastFurnaceRules.State.RUNNING, plan.top().state());
        double iron = 0, left = 1;
        int seconds = 0;
        for (; left > 1e-9; seconds++) {
            var result = BlastFurnaceRules.solve(right.scaled(left), 293, 7, 1);
            double share = Math.min(1, result.fraction());
            iron += result.hotMetal().amountOf(TRTRSubstances.IRON) * share / result.fraction();
            left *= 1 - share;
        }
        assertEquals(iron, plan.ironMol(), 0.01);
        assertEquals(plan.top().seconds(), seconds, 1);
        assertTrue(BlastTrial.plan(List.of(new Burden(right.ore(), right.coke(), stone.scaled(40))), 293, 7, 1, coke, stone, 400, 500).tooBasic());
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
}
