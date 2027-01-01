package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.trtr.chem.Mixture;
import org.junit.jupiter.api.Test;

/** 陶窑的试算说的，照着真烧一遍就是那样（docs/054 第 17 条）。 */
class KilnTrialTest {
    private static final double SAFE_K = KilnRules.FINE_CLAY_SHOCK_K;

    /** 坯料用名字代替，规则都问真的；矿石是成分本身。 */
    private static final KilnTrial.Wares<Object> WARES = new KilnTrial.Wares<>() {
        @Override
        public Object fired(Object ware, double kelvin, boolean smothered) {
            if (ware instanceof Mixture ore) {
                Mixture after = Roasting.fire(ore, kelvin).solids();
                return KilnRules.sameComposition(ore, after) || smothered && KilnRules.needsAir(ore, after) ? null : after;
            }
            return switch ((String) ware) {
                case "clay" -> KilnRules.ceramicStage(kelvin) == KilnRules.CeramicStage.RAW ? null : "brick";
                case "blank" -> KilnRules.ceramicStage(kelvin) == KilnRules.CeramicStage.STONEWARE ? "crucible" : null;
                case "stone" -> LimeRules.product(LimeRules.limestone(), kelvin) == LimeRules.LimeProduct.QUICKLIME ? "lime" : null;
                case "refractory" -> LimeRules.refractoryFired(kelvin) ? "firebrick" : null;
                default -> null;
            };
        }

        @Override
        public int soakSeconds(Object ware) {
            return "stone".equals(ware) ? LimeRules.CALCINE_SECONDS : KilnRules.SOAK_SECONDS;
        }

        @Override
        public boolean finished(Object ware, boolean smothered) {
            return fired(ware, 1500, false) == null && fired(ware, 1000, false) == null;
        }

        @Override
        public boolean same(Object a, Object b) {
            return a instanceof Mixture one && b instanceof Mixture other ? KilnRules.sameComposition(one, other) : a.equals(b);
        }
    };

    private final KilnTrial<Object> trial = new KilnTrial<>(WARES, SAFE_K);

    private static KilnTrial.Kiln kiln(int chimney, double air) {
        return new KilnTrial.Kiln(FurnaceParams.potteryKiln(chimney).toBuilder().damper(air).build(),
                FurnaceParams.potteryKiln(3).toBuilder().damper(1.25).build(), FurnaceFuel.CHARCOAL);
    }

    private KilnTrial.Plan plan(FurnaceModel furnace, KilnTrial.Kiln kiln, FurnaceFuel fuel, Object... load) {
        return trial.plan(KilnTrial.Fire.of(furnace), kiln, Arrays.asList(load), new int[load.length], fuel);
    }

    /** 真烧：每秒一步，烧到 until 秒；返回全部烧成的那一秒，没烧成是 −1。 */
    private static int fire(FurnaceModel furnace, FurnaceParams params, int until, List<Object> wares, int[] soaked) {
        int fired = -1;
        furnace.ignite();
        for (int second = 1; second <= until; second++) {
            furnace.step(params, true);
            KilnTrial.soak(wares, soaked, furnace.temperature(), furnace.isLit() && params.smothered(), WARES, (before, after) -> {});
            if (fired < 0 && wares.stream().allMatch(ware -> ware == null || WARES.finished(ware, false))) fired = second;
        }
        return fired;
    }

    private static int fire(FurnaceModel furnace, FurnaceParams params, int until, Object... load) {
        return fire(furnace, params, until, new ArrayList<>(Arrays.asList(load)), new int[load.length]);
    }

    private static FurnaceModel hearth(double kelvin, int firewood, int charcoal) {
        FurnaceModel furnace = new FurnaceModel();
        furnace.restore(kelvin, null, 0, false, 0, 0);
        furnace.setFuel(FurnaceFuel.FIREWOOD, firewood);
        furnace.setFuel(FurnaceFuel.CHARCOAL, charcoal);
        return furnace;
    }

    @Test
    void whatTheTrialSaysIsWhatTheFiringDoes() {
        // A cold kiln of clay and limestone, a stick of firewood already in, a damper half shut.
        KilnTrial.Kiln kiln = kiln(1, 0.7);
        KilnTrial.Plan plan = plan(hearth(293, 1, 0), kiln, FurnaceFuel.CHARCOAL, "clay", "stone", null);
        assertEquals(KilnTrial.State.SHORT, plan.state());
        double clay = plan.goals().get(0).needK(), stone = plan.goals().get(1).needK();
        assertTrue(clay < stone && plan.needs().length == 2 && WARES.fired("stone", stone, false) != null && WARES.fired("stone", stone - 1, false) == null,
                "Each asks for its own heat: " + clay + ", " + stone);
        FurnaceModel real = hearth(293, 1, plan.missing());
        assertEquals(plan.outcome().firedAfter(), fire(real, kiln.now(), plan.outcome().coolAfter(), "clay", "stone", null));
        assertTrue(!real.isLit() && real.temperature() <= SAFE_K, "Cool enough to draw: " + real.temperature());
        assertEquals(-1, fire(hearth(293, 1, plan.missing() - 1), kiln.now(), 3000, "clay", "stone", null), "One piece fewer does not do it");

        // Half way through, with the fire alight: what is left to do from here comes to the same end.
        FurnaceModel going = hearth(293, 1, plan.missing());
        List<Object> inside = new ArrayList<>(Arrays.asList("clay", "stone", null));
        int[] soaked = new int[3];
        fire(going, kiln.now(), 41, inside, soaked);
        KilnTrial.Plan rest = trial.plan(KilnTrial.Fire.of(going), kiln, inside, soaked, FurnaceFuel.CHARCOAL);
        assertEquals(KilnTrial.State.READY, rest.state());
        assertEquals(plan.outcome().firedAfter(), 41 + rest.outcome().firedAfter());

        // The warmth of the last firing saves fuel.
        assertTrue(plan(hearth(1100, 0, 0), kiln, FurnaceFuel.FIREWOOD, "clay").missing()
                < plan(hearth(293, 0, 0), kiln, FurnaceFuel.FIREWOOD, "clay").missing());
        assertTrue(plan(hearth(1100, 0, 0), kiln, FurnaceFuel.FIREWOOD, "brick").coolNow() > 0);

        // Firewood alone never makes a crucible without a chimney; charcoal does; a firebrick needs another kiln.
        KilnTrial.Plan cool = plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.FIREWOOD, "blank");
        assertEquals(KilnTrial.State.TOO_COOL, cool.state());
        assertTrue(cool.missing() == 0 && cool.outcome().peakK() < cool.needs()[0]);
        assertEquals(KilnTrial.State.SHORT, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.CHARCOAL, "blank").state());
        assertEquals(KilnTrial.State.BEYOND, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.CHARCOAL, "refractory").state());

        // Sulphide ore is roasted by the air: with the damper shut there is none, however hot the kiln.
        Mixture ore = Ores.chalcocite();
        KilnTrial.Plan shut = plan(hearth(293, 0, 4), kiln(0, 0.35), FurnaceFuel.CHARCOAL, ore);
        assertTrue(shut.airless() && shut.state() == KilnTrial.State.TOO_COOL, "Shut in: " + shut);
        assertFalse(plan(hearth(293, 0, 4), kiln(0, 1), FurnaceFuel.CHARCOAL, ore).airless());

        // Galena loses its sulphur between 900 and 1100 K only: a charcoal fire rushes past that, a damped wood fire stays in it.
        Mixture galena = Mixture.of(293, DressingSubstances.GALENA, 4);
        assertEquals(KilnTrial.State.TOO_HOT, plan(hearth(293, 0, 2), kiln(0, 1), FurnaceFuel.CHARCOAL, galena).state());
        KilnTrial.Kiln damped = kiln(0, 0.7);
        KilnTrial.Plan slow = plan(hearth(293, 0, 0), damped, FurnaceFuel.FIREWOOD, galena);
        assertEquals(KilnTrial.State.SHORT, slow.state());
        assertEquals(slow.outcome().firedAfter(), fire(hearth(293, slow.missing(), 0), damped.now(), slow.outcome().coolAfter(), galena));
        assertEquals(KilnTrial.State.IDLE, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.FIREWOOD, null, "brick").state());
    }
}
