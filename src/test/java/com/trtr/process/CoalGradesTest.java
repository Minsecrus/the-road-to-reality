package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.CoalGrades.Grade;
import org.junit.jupiter.api.Test;

/** 煤的档次与洗煤（docs/014 焦炭、015 燃料、019 重选）的参考值。 */
class CoalGradesTest {
    private static FurnaceParams grate() {
        return FurnaceParams.potteryKiln(3);
    }

    @Test
    void heatValuesFollowTheComposition() {
        assertEquals(IronworksFuels.COAL_JOULES, CoalGrades.heatJoules(CoalGrades.composition(Grade.BITUMINOUS)), 0.02e6,
                "the formula gives the 3.3 MJ of docs/014 for bituminous coal");
        assertEquals(2.08e6, CoalGrades.heatJoules(CoalGrades.composition(Grade.LIGNITE)), 0.02e6);
        assertEquals(3.81e6, CoalGrades.heatJoules(CoalGrades.composition(Grade.ANTHRACITE)), 0.02e6);
        assertEquals(3.10e6, CoalGrades.heatJoules(CoalGrades.composition(Grade.WASHED)), 0.02e6);
        // and the boiler burns them at those values, not as firewood
        assertEquals(2.08e6, IronworksFuels.joules(CoalGrades.LIGNITE), 0.02e6);
        assertEquals(3.81e6, IronworksFuels.joules(CoalGrades.ANTHRACITE), 0.02e6);
        assertEquals(IronworksFuels.COAL_JOULES, IronworksFuels.joules(IronworksFuels.COAL), 1e-9);
        assertEquals(IronworksFuels.FIREWOOD_JOULES, IronworksFuels.joules(FurnaceFuel.FIREWOOD), 1e-9);
        assertTrue(IronworksFuels.joules(CoalGrades.LIGNITE) < IronworksFuels.FIREWOOD_JOULES, "lignite is poorer than firewood");
    }

    @Test
    void ligniteIsWetAndAnthraciteHasNoVolatiles() {
        assertEquals(0.31, CoalGrades.moisture(CoalGrades.composition(Grade.LIGNITE)), 0.02);
        assertEquals(0, CoalGrades.moisture(CoalGrades.composition(Grade.BITUMINOUS)), 1e-9);
        assertTrue(CoalGrades.volatiles(CoalGrades.composition(Grade.ANTHRACITE)) < 0.012);
        assertTrue(CoalGrades.volatiles(CoalGrades.composition(Grade.BITUMINOUS)) > 0.04);
        // the wetter the coal, the softer the fire
        assertTrue(CoalGrades.LIGNITE.flameK() < IronworksFuels.COAL.flameK());
        assertTrue(IronworksFuels.COAL.flameK() < CoalGrades.ANTHRACITE.flameK());
        assertTrue(CoalGrades.ANTHRACITE.flameK() < IronworksFuels.COKE.flameK(), "coke is still the hottest");
        assertTrue(CoalGrades.LIGNITE.ceilingK() < 1500 && CoalGrades.ANTHRACITE.ceilingK() > IronworksFuels.COAL.ceilingK());
        assertTrue(CoalGrades.LIGNITE.burnSeconds() < IronworksFuels.COAL.burnSeconds()
                && IronworksFuels.COAL.burnSeconds() < CoalGrades.ANTHRACITE.burnSeconds());
        assertEquals(5, CoalGrades.LIGNITE.carbonMol(), 1e-9);
        assertEquals(11, CoalGrades.ANTHRACITE.carbonMol(), 1e-9);
    }

    @Test
    void onlyBituminousCoalCakes() {
        assertTrue(CoalGrades.cakes(Grade.BITUMINOUS) && CoalGrades.cakes(Grade.WASHED));
        assertFalse(CoalGrades.cakes(Grade.LIGNITE));
        assertFalse(CoalGrades.cakes(Grade.ANTHRACITE));
        assertEquals(Grade.ANTHRACITE, CoalGrades.gradeOf(CoalGrades.ANTHRACITE));
        assertEquals(Grade.BITUMINOUS, CoalGrades.gradeOf(IronworksFuels.COAL));
        assertNull(CoalGrades.gradeOf(FurnaceFuel.CHARCOAL));
    }

    @Test
    void anthraciteNeedsAHotHearthToCatch() {
        assertEquals(700, FurnaceFuel.kindlingK(CoalGrades.ANTHRACITE), 1e-9);
        assertEquals(0, FurnaceFuel.kindlingK(IronworksFuels.COAL), 1e-9);
        assertEquals(0, FurnaceFuel.kindlingK(CoalGrades.LIGNITE), 1e-9);
        assertFalse(CoalGrades.kindles(CoalGrades.ANTHRACITE, Heat.AMBIENT_K));
        assertTrue(CoalGrades.kindles(CoalGrades.ANTHRACITE, 800));

        // a cold hearth full of anthracite: the torch does nothing
        FurnaceParams params = grate();
        FurnaceModel cold = new FurnaceModel();
        for (int i = 0; i < 4; i++) assertTrue(cold.addFuel(CoalGrades.ANTHRACITE, params));
        assertFalse(cold.ignite(), "anthracite alone will not light");
        assertFalse(cold.isLit());
        // with kindling on top: the wood lights, heats the hearth, and the anthracite takes over
        assertTrue(cold.addFuel(FurnaceFuel.FIREWOOD, params));
        assertTrue(cold.addFuel(FurnaceFuel.FIREWOOD, params));
        assertTrue(cold.ignite());
        cold.step(params, true);
        assertEquals(FurnaceFuel.FIREWOOD, cold.burning(), "the wood burns first although anthracite is the hotter fuel");
        int seconds = 1;
        while (cold.burning() != CoalGrades.ANTHRACITE && seconds < 400) {
            cold.step(params, true);
            seconds++;
        }
        assertEquals(CoalGrades.ANTHRACITE, cold.burning(), "once the hearth is hot the anthracite catches");
        assertTrue(cold.temperature() >= 700, "hearth at " + cold.temperature());
        assertTrue(cold.isLit());

        // one stick is not enough if the hearth never reaches 700 K before it is gone: the fire dies on the anthracite
        FurnaceModel dying = new FurnaceModel();
        dying.addFuel(CoalGrades.ANTHRACITE, params);
        dying.restore(400, null, 0, true, 0, 0); // the kindling has just burnt out with the hearth at 400 K
        dying.step(params, true);
        assertFalse(dying.isLit(), "a lukewarm hearth cannot pass the fire on to anthracite");
        assertEquals(1, dying.fuelCount(CoalGrades.ANTHRACITE), "and the anthracite is still there");

        // lignite lights like any coal
        FurnaceModel brown = new FurnaceModel();
        brown.addFuel(CoalGrades.LIGNITE, params);
        assertTrue(brown.ignite());
        brown.step(params, true);
        assertEquals(CoalGrades.LIGNITE, brown.burning());
        assertTrue(params.targetK(CoalGrades.LIGNITE, false) < params.targetK(IronworksFuels.COAL, false) - 100, "a soft fire");
        assertTrue(params.targetK(CoalGrades.ANTHRACITE, false) > params.targetK(IronworksFuels.COAL, false), "and a hard one");
    }

    @Test
    void theJigTakesSixTenthsOfTheSulfurAndHalfTheAsh() {
        assertEquals(0.60, CoalWashing.pyriteRemoved(Dressing.Gravity.JIG), 1e-9);
        assertEquals(0.4992, CoalWashing.ashRemoved(Dressing.Gravity.JIG), 1e-9);
        assertEquals(0.06, CoalWashing.coalLost(Dressing.Gravity.JIG), 1e-9);
        assertTrue(CoalWashing.coalLost(Dressing.Gravity.SHAKING_TABLE) < CoalWashing.coalLost(Dressing.Gravity.BUDDLE));

        Mixture coal = Coking.coal();
        CoalWashing.Washed washed = CoalWashing.wash(coal, Dressing.Gravity.JIG);
        assertEquals(0.04, washed.clean().amountOf(IronworksChemistry.PYRITE), 1e-9);
        assertEquals(0.25, washed.clean().amountOf(TRTRSubstances.SILICA), 1e-3);
        assertEquals(7.52, washed.clean().amountOf(TRTRSubstances.CARBON), 1e-9);
        // nothing is made or lost
        Mixture sum = washed.clean().plusAll(washed.refuse());
        for (var entry : coal.asMap().entrySet()) {
            assertEquals(entry.getValue(), sum.amountOf(entry.getKey()), 1e-9, entry.getKey().id());
        }
        assertTrue(CoalGrades.sulfurPercent(washed.clean()) < 0.52 * CoalGrades.sulfurPercent(coal),
                CoalGrades.sulfurPercent(coal) + "% -> " + CoalGrades.sulfurPercent(washed.clean()) + "%");
        assertTrue(CoalGrades.ashPercent(washed.clean()) < 0.65 * CoalGrades.ashPercent(coal));
        assertTrue(CoalGrades.sulfurPercent(washed.refuse()) > 2.5 * CoalGrades.sulfurPercent(coal), "the refuse is pyritic");
    }

    @Test
    void washedCoalMakesLowSulfurCoke() {
        Mixture plain = Coking.coke();
        Mixture clean = Coking.coke(CoalWashing.washedCoal(), Coking.Method.BEEHIVE);
        assertEquals(Coking.COKE_CARBON_MOL, clean.amountOf(TRTRSubstances.CARBON), 1e-9);
        assertEquals(0.171, plain.amountOf(TRTRSubstances.TROILITE), 0.002);
        assertEquals(0.0686, clean.amountOf(TRTRSubstances.TROILITE), 0.001);
        assertEquals(0.4, clean.amountOf(TRTRSubstances.TROILITE) / plain.amountOf(TRTRSubstances.TROILITE), 1e-6);
        assertTrue(clean.amountOf(TRTRSubstances.SILICA) < 0.51 * plain.amountOf(TRTRSubstances.SILICA));
        // ten washed coal still give seven coke, and less sulfur goes up the chimney
        Coking.Batch batch = Coking.batch(10, Coking.Method.BEEHIVE, CoalWashing.washedCoal());
        assertEquals(7, batch.coke());
        assertEquals(0.4 * Coking.batch(10, Coking.Method.BEEHIVE).sulfurToAirMol(), batch.sulfurToAirMol(), 1e-9);
        assertTrue(7 * Coking.COKE_CARBON_MOL <= 10 * CoalWashing.washedCoal().amountOf(TRTRSubstances.CARBON), "carbon is conserved");
    }
}
