package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.trtr.chem.Enthalpies;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryScan;
import com.trtr.process.FurnaceTrial.Setup;
import com.trtr.process.FurnaceTrial.State;
import com.trtr.process.FurnaceTrial.Tending;
import org.junit.jupiter.api.Test;

/** 试算说的，照着真烧一遍就是那样（docs/054 第 17 条）：陶窑、砌筑的石灰窑、鼓风的坩埚炉用的是同一份。 */
class FurnaceTrialTest {
    /** 坯料用名字代替，规则都问真的；矿石是成分本身。 */
    private static final WareFiring.Wares<Object> WARES = new WareFiring.Wares<>() {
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
        public double heat(Object before, Object after) {
            return "stone".equals(before) ? Enthalpies.fired(LimeRules.limestone(), LimeRules.quicklime()) : 0;
        }

        @Override
        public boolean finished(Object ware, boolean smothered) {
            return fired(ware, 1500, false) == null && fired(ware, 1000, false) == null;
        }

        @Override
        public boolean same(Object a, Object b) {
            return a instanceof Mixture one && b instanceof Mixture other ? KilnRules.sameComposition(one, other) : a.equals(b);
        }

        @Override
        public double shockK(Object ware) {
            return "brick".equals(ware) ? KilnRules.FINE_CLAY_SHOCK_K : Double.POSITIVE_INFINITY;
        }
    };

    private final WareFiring<Object> firing = new WareFiring<>(WARES);

    private static FurnaceParams kiln(int chimney, double air) {
        return FurnaceParams.potteryKiln(chimney).toBuilder().damper(air).build();
    }

    private FurnaceTrial.Plan plan(FurnaceModel furnace, FurnaceParams params, FurnaceFuel fuel, Object... load) {
        return FurnaceTrial.plan(furnace, Setup.of(params), firing.load(Arrays.asList(load), new double[load.length], params), fuel,
                Setup.of(kiln(3, 1.25)), FurnaceFuel.CHARCOAL);
    }

    /** 真烧：每秒一步，烧到 until 秒；返回全部烧成的那一秒，没烧成是 −1。 */
    private static int fire(FurnaceModel furnace, FurnaceParams params, int until, List<Object> wares, double[] soaked) {
        int fired = -1;
        furnace.ignite();
        for (int second = 1; second <= until; second++) {
            furnace.step(params, true);
            WareFiring.soak(wares, soaked, furnace, slot -> 0, furnace.isLit() && params.smothered(), WARES, (before, after) -> {});
            if (fired < 0 && wares.stream().allMatch(ware -> ware == null || WARES.finished(ware, false))) fired = second;
        }
        return fired;
    }

    private static int fire(FurnaceModel furnace, FurnaceParams params, int until, Object... load) {
        return fire(furnace, params, until, new ArrayList<>(Arrays.asList(load)), new double[load.length]);
    }

    private static FurnaceModel hearth(double kelvin, int firewood, int charcoal) {
        FurnaceModel furnace = new FurnaceModel();
        furnace.restore(kelvin, null, 0, false, 0, 0);
        furnace.setFuel(FurnaceFuel.FIREWOOD, firewood);
        furnace.setFuel(FurnaceFuel.CHARCOAL, charcoal);
        return furnace;
    }

    @Test
    void whatTheTrialSaysIsWhatTheKilnDoes() {
        // A cold kiln of clay and limestone, a stick of firewood already in, a tall chimney.
        FurnaceParams kiln = kiln(3, 1);
        FurnaceTrial.Plan plan = plan(hearth(293, 1, 0), kiln, FurnaceFuel.CHARCOAL, "clay", "stone", null);
        assertEquals(State.SHORT, plan.state());
        assertTrue(plan.needs().length == 2 && WARES.fired("stone", plan.hottestNeed(), false) != null && WARES.fired("stone", plan.hottestNeed() - 1, false) == null,
                "Each asks for its own heat: " + Arrays.toString(plan.needs()));
        FurnaceModel real = hearth(293, 1, plan.missing());
        assertEquals(plan.outcome().firedAfter(), fire(real, kiln, plan.outcome().coolAfter(), "clay", "stone", null));
        assertTrue(!real.isLit() && real.temperature() <= KilnRules.FINE_CLAY_SHOCK_K, "Cool enough to draw the bricks: " + real.temperature());
        assertEquals(-1, fire(hearth(293, 1, plan.missing() - 1), kiln, 3000, "clay", "stone", null), "One piece fewer does not do it");

        // Half way through, with the fire alight: what is left to do from here comes to the same end.
        FurnaceModel going = hearth(293, 1, plan.missing());
        List<Object> inside = new ArrayList<>(Arrays.asList("clay", "stone", null));
        double[] soaked = new double[3];
        fire(going, kiln, 41, inside, soaked);
        FurnaceTrial.Plan rest = FurnaceTrial.plan(going, Setup.of(kiln), firing.load(inside, soaked, kiln), FurnaceFuel.CHARCOAL, null, null);
        assertEquals(State.READY, rest.state());
        assertEquals(plan.outcome().firedAfter(), 41 + rest.outcome().firedAfter());

        // The warmth of the last firing saves fuel, and bricks have to wait for it to go.
        assertTrue(plan(hearth(1100, 0, 0), kiln, FurnaceFuel.FIREWOOD, "clay").missing() < plan(hearth(293, 0, 0), kiln, FurnaceFuel.FIREWOOD, "clay").missing());
        assertTrue(plan(hearth(1100, 0, 0), kiln, FurnaceFuel.FIREWOOD, "brick").coolNow() > 0);
        assertEquals(0, plan(hearth(1100, 0, 0), kiln, FurnaceFuel.FIREWOOD, "lime").coolNow());

        // On the snow the same kiln starts colder, takes longer to fire and is sooner cool enough to draw than in the desert; the trial knows.
        FurnaceTrial.Plan[] placed = new FurnaceTrial.Plan[2];
        for (int place = 0; place < 2; place++) {
            double air = place == 0 ? 258 : 313;
            FurnaceParams here = kiln(0, 1).withAmbient(air);
            placed[place] = plan(hearth(air, 3, 0), here, FurnaceFuel.FIREWOOD, "clay");
            FurnaceModel there = hearth(air, 3, 0);
            assertEquals(placed[place].outcome().firedAfter(), fire(there, here, placed[place].outcome().coolAfter(), "clay"));
            assertTrue(there.temperature() <= KilnRules.FINE_CLAY_SHOCK_K);
        }
        assertTrue(placed[0].outcome().firedAfter() > placed[1].outcome().firedAfter() && placed[0].outcome().coolAfter() < placed[1].outcome().coolAfter(),
                placed[0].outcome() + " on the snow, " + placed[1].outcome() + " in the desert");

        // Firewood alone never makes a crucible without a chimney; charcoal does; a firebrick needs another kiln.
        FurnaceTrial.Plan cool = plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.FIREWOOD, "blank");
        assertEquals(State.TOO_COOL, cool.state());
        assertTrue(cool.missing() == 0 && cool.outcome().peakK() < cool.hottestNeed());
        assertEquals(State.SHORT, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.CHARCOAL, "blank").state());
        assertEquals(State.BEYOND, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.CHARCOAL, "refractory").state());
        assertEquals(State.IDLE, plan(hearth(293, 0, 0), kiln(0, 1), FurnaceFuel.FIREWOOD, null, "brick").state());

        // Sulphide ore is roasted by the air: with the damper shut on a hot kiln there is none.
        assertEquals(State.NO_AIR, plan(hearth(1150, 0, 4), kiln(0, 0.35), FurnaceFuel.CHARCOAL, Ores.chalcocite()).state());
        // Galena loses its sulphur between 900 and 1100 K only: a charcoal fire rushes past that, a damped wood fire stays in it.
        Mixture galena = Mixture.of(293, DressingSubstances.GALENA, 4);
        assertEquals(State.TOO_HOT, plan(hearth(293, 0, 2), kiln(0, 1), FurnaceFuel.CHARCOAL, galena).state());
        FurnaceParams damped = kiln(0, 0.7);
        FurnaceTrial.Plan slow = plan(hearth(293, 0, 0), damped, FurnaceFuel.FIREWOOD, galena);
        assertEquals(State.SHORT, slow.state());
        assertEquals(slow.outcome().firedAfter(), fire(hearth(293, slow.missing(), 0), damped, slow.outcome().firedAfter(), galena));
    }

    /** 同一份试算，换一座砌筑的竖窑、烧无烟煤：要有木柴引火，抽风和散热按砌体算。 */
    @Test
    void theSameTrialServesAMasonryShaftBurningCoal() {
        MasonryScan.Pos origin = new MasonryScan.Pos(0, 0, 0);
        FurnaceParams shaft = FurnaceParams.masonry(new MasonryScan(MasonryScan.Failure.NONE, null, origin, 5, 5, 1, 1, 1, List.of(), 0, 1, 21, 22, 1500,
                Cell.Lining.NEUTRAL, true, false, origin, origin, List.of(), List.of())).build();
        assertEquals(State.TOO_COOL, plan(hearth(293, 0, 0), shaft, CoalGrades.ANTHRACITE, "stone").state(), "Nothing to kindle the coal with");
        FurnaceTrial.Plan plan = plan(hearth(293, 3, 0), shaft, CoalGrades.ANTHRACITE, "stone", "blank");
        assertEquals(State.SHORT, plan.state());
        FurnaceModel real = hearth(293, 3, 0);
        real.setFuel(CoalGrades.ANTHRACITE, plan.missing());
        assertEquals(plan.outcome().firedAfter(), fire(real, shaft, plan.outcome().firedAfter() + 1, "stone", "blank"));
    }

    /** 同一份试算，换成料化在炉膛里的坩埚炉：不鼓风化不开铜，一直压着风箱就行。 */
    @Test
    void theSameTrialServesAChargeThatMeltsInTheHearth() {
        FurnaceParams furnace = FurnaceParams.crucibleFurnace();
        FurnaceModel cold = new FurnaceModel();
        cold.setContents(Mixture.of(293, TRTRSubstances.COPPER, 20));
        class Melt implements FurnaceTrial.Charge {
            @Override
            public FurnaceTrial.Charge copy() {
                return this;
            }

            @Override
            public boolean done(FurnaceModel now) {
                return new Crucible(now).molten(now.temperature());
            }

            @Override
            public boolean keeps(FurnaceModel now) {
                return true; // it is poured, not left to cool
            }

            @Override
            public double[] needsK() {
                return new double[] {new Crucible(cold).liquidus()};
            }
        }
        Setup still = new Setup(furnace, false, Tending.NONE), blown = new Setup(furnace, false, Tending.BLOWN);
        assertEquals(State.TOO_COOL, FurnaceTrial.plan(cold, still, new Melt(), FurnaceFuel.CHARCOAL, blown, FurnaceFuel.CHARCOAL).state());
        FurnaceTrial.Plan plan = FurnaceTrial.plan(cold, blown, new Melt(), FurnaceFuel.CHARCOAL, null, null);
        assertEquals(State.SHORT, plan.state());
        FurnaceModel real = cold.copy();
        real.setFuel(FurnaceFuel.CHARCOAL, plan.missing());
        real.ignite();
        for (int second = 0; second < plan.outcome().firedAfter(); second++) {
            assertTrue(!new Crucible(real).molten(real.temperature()), "Not before its time");
            Tending.BLOWN.second(real);
            real.step(furnace, false);
        }
        assertTrue(new Crucible(real).molten(real.temperature()));
    }

    /** 石灰岩分解要的热一分不少都从火里来；窑膛越高的地方越凉、越晚热，底层先成，上层要等它吃饱。 */
    @Test
    void stoneTakesItsHeatFromTheFireTierByTier() {
        FurnaceParams params = FurnaceParams.potteryKiln(3);
        FurnaceModel furnace = hearth(293, 0, 0), empty = hearth(293, 0, 0);
        for (FurnaceModel each : new FurnaceModel[] {furnace, empty}) {
            each.setFuel(FurnaceFuel.CHARCOAL, 200);
            each.divide(params);
            each.ignite();
        }
        List<Object> load = new ArrayList<>(List.of("stone", "stone"));
        double[] soaked = new double[2];
        int[] done = {0, 0};
        double stalled = 0;
        for (int second = 1; second <= 2000 && (done[0] == 0 || done[1] == 0); second++) {
            for (int tier = 0; tier < 2; tier++) furnace.setWare(tier, LimeRules.limestone(), 293);
            furnace.step(params, true);
            empty.step(params, true);
            WareFiring.soak(load, soaked, furnace, slot -> slot, false, WARES, (before, after) -> {});
            for (int slot = 0; slot < 2; slot++) if (done[slot] == 0 && "lime".equals(load.get(slot))) done[slot] = second;
            if (done[0] == 0 && soaked[0] > 1) stalled = Math.max(stalled, furnace.temperature());
        }
        assertTrue(done[0] > 0 && done[1] > done[0], "The bottom first: " + Arrays.toString(done));
        assertTrue(stalled < 1180 && empty.temperature() > 1400, "While it takes heat the stone holds the kiln at " + stalled + ", the empty one is at " + empty.temperature());
        assertTrue(empty.temperature(1) < empty.temperature() - 30 && empty.exhaustK() == empty.temperature(1), "It is cooler higher up, and the smoke leaves as cool as that");
        assertEquals(params.targetK(FurnaceFuel.CHARCOAL, 0, 1), empty.temperature(1), 2);
    }
}
