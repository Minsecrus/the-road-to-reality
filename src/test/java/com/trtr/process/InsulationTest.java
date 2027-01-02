package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.network.NetworkGraph;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 绝缘、接地、分级：一台电机从新用到旧，雨里雨外，接地前后；和漏掉的电要不要有人发。 */
class InsulationTest {
    private static final Insulation.Air DRY = new Insulation.Air(false, 0.5, false), MUGGY = new Insulation.Air(false, 1, false), RAIN = new Insulation.Air(true, 1, true),
            SUN = new Insulation.Air(false, 0.5, true);

    @Test
    void aWindingDrinksWhenItStandsIdleAndDriesWhenItWorks() {
        Insulation motor = new Insulation(Insulation.Kind.WINDING);
        double fresh = motor.ohms();
        assertTrue(fresh > 1e8, "New and dry it reads hundreds of megohms: " + fresh);
        motor.pass(24 * 3600, 0, MUGGY);
        double idle = motor.ohms();
        assertTrue(idle > 1e5 && idle < 1e7, "Left standing in a damp cellar it is down to a megohm or so: " + idle);
        // one long step or many short ones come to the same
        Insulation steps = new Insulation(Insulation.Kind.WINDING);
        for (int second = 0; second < 7200; second++) steps.pass(1, 0, MUGGY);
        Insulation leap = new Insulation(Insulation.Kind.WINDING);
        leap.pass(7200, 0, MUGGY);
        assertEquals(steps.damp(), leap.damp(), 0.02, "Walking away for two hours is the same as standing by");
        motor.pass(2 * 3600, 1, MUGGY);
        assertTrue(motor.damp() < 0.05, "An hour or two of work drives it out again, cellar or not: " + motor.damp());

        Insulation outdoors = new Insulation(Insulation.Kind.WINDING);
        outdoors.pass(1200, 0, RAIN);
        assertTrue(outdoors.ohms() < 1e5, "A day of rain and it is soaked: " + outdoors.ohms());
        assertTrue(outdoors.holds(110), "Low voltage only leaks through a wet winding");
        assertFalse(outdoors.holds(6600), "High voltage goes straight through it");
        assertTrue(new Insulation(Insulation.Kind.WINDING).holds(6600), "A dry one holds");

        Insulation rated = new Insulation(Insulation.Kind.WINDING), stalled = new Insulation(Insulation.Kind.WINDING);
        rated.pass(100 * 3600, 1, DRY);
        stalled.pass(3600, 2.4, DRY);
        assertTrue(rated.aged() < 0.02, "At its rating it lasts for years: " + rated.aged());
        assertTrue(stalled.aged() > 0.9, "An hour locked solid and the cotton is charcoal: " + stalled.aged());

        Insulation rubber = new Insulation(Insulation.Kind.RUBBER), plastic = new Insulation(Insulation.Kind.PLASTIC), housed = new Insulation(Insulation.Kind.RUBBER);
        for (Insulation skin : new Insulation[] {rubber, plastic}) skin.pass(80 * 1200, 0, SUN);
        housed.pass(80 * 1200, 0, DRY);
        assertTrue(rubber.bare() && !plastic.bare() && !housed.bare(), "Sun cracks rubber, not plastic, and not rubber indoors");
        assertTrue(rubber.ohms() > 1e9, "Cracked but dry it still insulates");
        rubber.pass(1, 0, RAIN);
        assertTrue(rubber.ohms() < 1e5, "In the rain it leaks");
    }

    /** What is not a winding leaks in its own way, and never burns through. */
    @Test
    void aLampLeaksInTheRainAndAColdFurnaceUntilItIsWarm() {
        Insulation lamp = new Insulation(Insulation.Kind.FITTING), cell = new Insulation(Insulation.Kind.CELL), furnace = new Insulation(Insulation.Kind.HEATER);
        double dry = lamp.ohms();
        lamp.pass(1200, 1, new Insulation.Air(true, 1, true));
        double rained = lamp.ohms();
        lamp.pass(3600, 1, new Insulation.Air(false, 0.5, true));
        assertTrue(rained < dry / 1e3 && lamp.ohms() > rained * 100 && lamp.holds(600), "Wet porcelain " + rained + ", dried again " + lamp.ohms());
        assertTrue(cell.ohms() < 2e6, "A cell stands in its own splashes: " + cell.ohms());
        furnace.pass(24 * 3600, 0, MUGGY);
        double cold = furnace.ohms();
        furnace.pass(3600, 1, MUGGY);
        furnace.pass(3600, 0, new Insulation.Air(false, 0.5, false));
        assertTrue(cold < 1e6 && furnace.ohms() > 30 * cold && furnace.holds(600), "Standing cold it drank, a firing dried it: " + cold + ", " + furnace.ohms());
    }

    @Test
    void earthTakesTheCurrentOffTheHand() {
        double loose = Insulation.touch(110, 1000, Double.POSITIVE_INFINITY), earthed = Insulation.touch(110, 1000, 10);
        assertTrue(loose > 0.05 && Insulation.hurt(loose) > 8, "A bad winding on an unearthed frame: " + loose);
        assertTrue(earthed < 0.002 && Insulation.hurt(earthed) == 0, "The same frame earthed: " + earthed);
        double clay = 1 / (Conductors.rodSiemens(40 * 0.3, 0.5) + Conductors.rodSiemens(40, 0.5)), sand = 1 / Conductors.rodSiemens(1000, 1), rock = 1 / Conductors.rodSiemens(3000, 1);
        assertTrue(clay < 10 && sand > 200 && rock > 1000, "Wet clay " + clay + ", dry sand " + sand + ", rock " + rock);

        // a second fuse of the same size is no second step
        double sixty = Conductors.letsThrough(60, Conductors.FUSE_HEAT);
        assertFalse(Conductors.graded(sixty, sixty));
        assertFalse(Conductors.graded(Conductors.letsThrough(90, Conductors.WIRE_HEAT), sixty), "A breaker at 90 is too close to a fuse of 60");
        assertTrue(Conductors.graded(Conductors.letsThrough(200, Conductors.WIRE_HEAT), sixty));
        double heat = Conductors.heat(13, 120, 60), early = Conductors.opensAt(heat, 120, 60, 14), late = Conductors.opensAt(Conductors.heat(11.5, 120, 60), 120, 60, 14);
        assertTrue(early < late && late <= 1, "The one that was warmer goes first: " + early + ", " + late);
    }

    /** 电源 — 线 — 漏电的机器，旁边一台好机器；有没有接地极。 */
    @Test
    void whatLeaksIsCarriedByTheLineAndMadeByTheSource() {
        for (boolean earthed : new boolean[] {false, true}) {
            double[] sent = new double[1];
            Map<String, double[]> seen = new HashMap<>();
            NetworkGraph<String, ElectricNode, String> graph = new NetworkGraph<>();
            graph.add("source", new ElectricNode() {
                @Override public ElectricSupply supply() { return ElectricSupply.DC; }
                @Override public double generationWatts() { return 5000; }
                @Override public void supplied(double watts) { sent[0] = watts; }
            }, Map.of());
            graph.add("main", listening("main", seen, 0, Double.POSITIVE_INFINITY, 0.01), Map.of("source", "wire"));
            graph.add("good", listening("good", seen, 1000, 1e9, 0), Map.of("main", "wire"));
            graph.add("bad", listening("bad", seen, 1000, 90, 0), Map.of("main", "wire"));
            if (earthed) {
                graph.add("earth", new ElectricNode() {
                    @Override public double earthOhms() { return 10; }
                }, Map.of("main", "wire"));
            }
            ElectricSettlement.Result result = ElectricSettlement.settle(graph, graph.component("source"));
            double leak = earthed ? 110.0 / 100 : 0;
            assertEquals(leak, seen.get("main")[0], 1e-6, "All of it passes the main");
            assertEquals(leak, seen.get("bad")[0], 1e-6);
            assertEquals(0, seen.get("good")[0], 1e-6, "The branch beside it knows nothing");
            assertEquals((2000 + leak * 110) / 110, seen.get("main")[1], 1e-6, "It is current like any other");
            assertEquals(2000 + leak * 110 + result.lineLoss(), sent[0], 1e-3, "And somebody has to make it");
        }
    }

    private static ElectricNode listening(String name, Map<String, double[]> seen, double watts, double leak, double ohms) {
        return new ElectricNode() {
            @Override public double demandWatts() { return watts; }
            @Override public double leakOhms() { return leak; }
            @Override public double resistanceOhm() { return ohms; }
            @Override public void leaking(double amperes, double earth) { seen.put(name, new double[] {amperes, 0}); }
            @Override public void settled(ElectricSettlement.Result result, double ratio, double amperes) { seen.get(name)[1] = amperes; }
        };
    }
}
