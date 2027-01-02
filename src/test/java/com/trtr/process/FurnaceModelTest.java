package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryScan;
import org.junit.jupiter.api.Test;

/**
 * 通用炉窑模型（docs/018、025）：燃料层、自由砌筑炉的温度、炉衬、炉料。
 */
class FurnaceModelTest {
    private static final double EPS = 1e-9;

    private static MasonryScan scan(int height, double ratingK, Cell.Lining lining, boolean mortared, boolean doubleWalled,
            int openings) {
        MasonryScan.Pos origin = new MasonryScan.Pos(0, 0, 0);
        return new MasonryScan(MasonryScan.Failure.NONE, null, origin, height, height, 1, 1, 1, List.of(), openings, 1,
                4 * height + 1, 4 * height + 2, ratingK, lining, mortared, doubleWalled, origin, origin, List.of(), List.of());
    }

    private static FurnaceParams kiln(int height, boolean mortared) {
        return FurnaceParams.masonry(scan(height, 1500, Cell.Lining.ACIDIC, mortared, false, 0)).blast(true).build();
    }

    @Test
    void hottestFuelBurnsFirstAndBurntPiecesAreCounted() {
        FurnaceParams params = FurnaceParams.potteryKiln(0);
        FurnaceModel model = new FurnaceModel();
        assertFalse(model.ignite(), "nothing to light");
        model.addFuel(FurnaceFuel.FIREWOOD, params);
        model.addFuel(FurnaceFuel.CHARCOAL, params);
        assertTrue(model.ignite());
        assertFalse(model.ignite(), "already lit");
        model.step(params, true);
        assertEquals(FurnaceFuel.CHARCOAL, model.burning());
        while (model.burntCount(FurnaceFuel.CHARCOAL) == 0) model.step(params, true);
        assertEquals(FurnaceFuel.FIREWOOD, model.burning());
        for (int second = 0; second < 120 && model.isLit(); second++) model.step(params, true);
        assertEquals(1, model.burntCount(FurnaceFuel.FIREWOOD));
        assertFalse(model.isLit());
        assertEquals(1, model.takeBurnt(FurnaceFuel.FIREWOOD, 8));
        assertEquals(0, model.burntCount(FurnaceFuel.FIREWOOD));
        FurnaceParams small = FurnaceParams.builder().fuelCapacity(2).build();
        FurnaceModel full = new FurnaceModel();
        assertTrue(full.addFuel(FurnaceFuel.CHARCOAL, small));
        assertTrue(full.addFuel(FurnaceFuel.CHARCOAL, small));
        assertFalse(full.addFuel(FurnaceFuel.CHARCOAL, small));
    }

    /** 冷炉膛里的无烟煤点不着；木柴先烧，烧热了它才接上；炉膛不够热时火就灭了，煤还在。 */
    @Test
    void anthraciteNeedsKindlingAndAHotHearth() {
        FurnaceParams params = FurnaceParams.potteryKiln(3);
        FurnaceModel model = new FurnaceModel();
        for (int i = 0; i < 4; i++) assertTrue(model.addFuel(CoalGrades.ANTHRACITE, params));
        assertFalse(model.ignite() || model.isLit(), "anthracite alone will not light");
        for (int i = 0; i < 2; i++) assertTrue(model.addFuel(FurnaceFuel.FIREWOOD, params));
        assertTrue(model.ignite());
        model.step(params, true);
        assertEquals(FurnaceFuel.FIREWOOD, model.burning());
        for (int second = 0; second < 400 && model.burning() != CoalGrades.ANTHRACITE; second++) model.step(params, true);
        assertEquals(CoalGrades.ANTHRACITE, model.burning());
        assertTrue(model.isLit() && model.temperature() >= FurnaceFuel.kindlingK(CoalGrades.ANTHRACITE));

        FurnaceModel dying = new FurnaceModel();
        dying.addFuel(CoalGrades.ANTHRACITE, params);
        dying.restore(400, null, 0.0, true, 0.0, 0); // the kindling has just burnt out with the hearth at 400 K
        dying.step(params, true);
        assertFalse(dying.isLit());
        assertEquals(1, dying.fuelCount(CoalGrades.ANTHRACITE));
    }

    /** 炉温的走向：烟囱越高越热、鼓风更热、都热不过火焰自己；干砌漏风、多开口更冷，双层壁更热；冷空气里的炉子也凉一点。 */
    @Test
    void steadyTemperatureFollowsDraughtBlastAndMasonry() {
        for (FurnaceFuel fuel : new FurnaceFuel[] {FurnaceFuel.FIREWOOD, FurnaceFuel.CHARCOAL}) {
            double previous = Heat.AMBIENT_K;
            for (int height = 1; height <= 12; height++) {
                double natural = kiln(height, true).targetK(fuel, false);
                double blown = kiln(height, true).targetK(fuel, true);
                assertTrue(natural > previous && (blown > natural || fuel == FurnaceFuel.FIREWOOD) && blown < fuel.flameK(), fuel + " " + height);
                assertTrue(kiln(height, false).targetK(fuel, false) < natural, "dry-laid masonry leaks");
                assertTrue(kiln(height, true).withAmbient(260).targetK(fuel, false) < natural);
                previous = natural;
            }
            double single = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, false, 0)).build().targetK(fuel, false);
            double doubled = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, true, 0)).build().targetK(fuel, false);
            double holed = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, false, 2)).build().targetK(fuel, false);
            assertTrue(holed < single && single < doubled);
            assertEquals(900, FurnaceParams.builder().maxTarget(900).build().targetK(fuel, false), EPS);
        }
        assertTrue(FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.FIREWOOD, false) < 1250
                && FurnaceParams.potteryKiln(3).targetK(FurnaceFuel.FIREWOOD, false) > 1250, "wood fires crucibles only under a chimney");
        FurnaceParams pot = FurnaceParams.crucibleFurnace();
        assertTrue(pot.targetK(FurnaceFuel.FIREWOOD, 3 * FurnaceModel.STROKE_MOL / FurnaceModel.BLAST_PER_PUMP) < 1358 && pot.targetK(FurnaceFuel.CHARCOAL, true) > 1500,
                "no bellows makes firewood melt copper; one does it with charcoal");
    }

    /** 每秒的热账：燃料放的 = 炉体和料多存的 + 烟气带走的 + 炉壁散的。料在中途化开，风箱也压着，账都要平。 */
    @Test
    void everyJouleIsAccountedFor() {
        FurnaceParams params = FurnaceParams.crucibleFurnace();
        FurnaceModel model = new FurnaceModel();
        model.setFuel(FurnaceFuel.CHARCOAL, 40);
        model.setContents(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 100));
        model.ignite();
        double stored = stored(model), in = 0, out = 0, first = stored;
        for (int second = 0; second < 600 && model.temperature() < 1450; second++) {
            if (second % FurnaceModel.BLAST_PER_PUMP == 0) model.pump();
            model.step(params, false);
            in += model.burntPieces() * params.burntJoules(FurnaceFuel.CHARCOAL);
            out += (Combustion.gasJoulesPerK(FurnaceFuel.CHARCOAL.flueGas()) * model.burntPieces() + params.lossWattsPerK()) * (model.temperature() - Heat.AMBIENT_K);
        }
        assertTrue(model.temperature() > 1400, "the copper is through: " + model.temperature());
        assertEquals(in, stored(model) - first + out, in * 1e-6, "joules in and out");
        assertTrue(stored(model) - first > 100 * TRTRSubstances.COPPER.fusionJoules(), "melting has been paid for");

        // What sits on the fire takes its heat out of the fire; a cold charge takes the edge off it; neither makes or loses any.
        double before = stored(model), got = model.draw(5e5, Heat.AMBIENT_K);
        assertEquals(5e5, got, EPS);
        assertEquals(before - got, stored(model), 1);
        Mixture cold = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 40);
        before = stored(model);
        double hot = model.temperature();
        assertTrue(model.charge(cold, params) && model.temperature() < hot); // by how much, the next line says: the heat is shared out, none of it lost
        assertEquals(before + cold.heatCapacity() * Heat.AMBIENT_K, stored(model), 1);

        // Nothing burns in an electric furnace: the current is the only heat, and the thermostat asks for no more than the charge and the walls take.
        FurnaceParams electric = FurnaceParams.builder().grate(0).loss(2.5).body(5000).build();
        double[] used = new double[2];
        for (int load = 0; load < 2; load++) {
            FurnaceModel hearth = new FurnaceModel();
            hearth.setContents(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 20 * (load + 1)));
            hearth.step(electric, false); // it takes the size of this furnace
            double start = stored(hearth), walls = 0;
            int second = 0;
            for (; hearth.temperature() < 1449; second++) {
                double watts = Math.min(3000, hearth.wantedJoules(electric, 1450));
                hearth.heat(watts);
                hearth.step(electric, false);
                used[load] += watts;
                walls += electric.lossWattsPerK() * (hearth.temperature() - Heat.AMBIENT_K);
            }
            assertEquals(used[load], stored(hearth) - start + walls, 1e-6 * used[load], "every watt is in the charge or through the walls");
            hearth.heat(hearth.wantedJoules(electric, 1450));
            hearth.step(electric, false);
            assertEquals(1450, hearth.temperature(), 1e-3, "and it holds where it is set");
        }
        assertTrue(used[1] > used[0] + 20 * TRTRSubstances.COPPER.fusionJoules(), "more metal, more current");
    }

    private static double stored(FurnaceModel model) {
        return model.capacity() * model.temperature() + model.contents().fusedJoules(model.temperature());
    }

    /** 装得多热得慢、费得多，可是摊到每块砖上，满窑比半窑省。 */
    @Test
    void aFullKilnTakesMoreWoodAndLessPerBrick() {
        double[] wood = new double[3];
        int[] seconds = new int[3];
        for (int i = 0; i < 3; i++) {
            int bricks = new int[] {1, 32, 64}[i];
            FurnaceParams params = FurnaceParams.potteryKiln(0);
            FurnaceModel model = new FurnaceModel();
            model.setWare(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.KAOLINITE, 1).scaled(bricks), Heat.AMBIENT_K);
            model.setFuel(FurnaceFuel.FIREWOOD, 16);
            model.ignite();
            while (KilnRules.ceramicStage(model.temperature()) == KilnRules.CeramicStage.RAW) {
                model.step(params, true);
                wood[i] += model.burntPieces();
                assertTrue(++seconds[i] < 600, bricks + " bricks at " + model.temperature());
            }
        }
        System.out.printf("bricks 1/32/64: %s s, %s wood%n", java.util.Arrays.toString(seconds), java.util.Arrays.toString(wood));
        assertTrue(seconds[0] < seconds[1] && seconds[1] < seconds[2] && wood[2] / 64 < wood[1] / 32 && wood[1] / 32 < wood[0]);
    }

    @Test
    void liningWearsByTheOvershootAndFailsWhenSpent() {
        // 两只风箱吹着木炭，红砖窑烧过了头。
        FurnaceParams params = kiln(6, true);
        FurnaceModel model = new FurnaceModel();
        model.setFuel(FurnaceFuel.CHARCOAL, 200);
        model.ignite();
        double expected = 0;
        int seconds = 0;
        while (!model.liningFailed(params) && seconds < 1000) {
            if (seconds % FurnaceModel.BLAST_PER_PUMP == 0) model.pump();
            model.step(params, true);
            seconds++;
            expected += Wear.brick(model.temperature() - 1500, 0);
            assertEquals(expected, model.liningWear(), 1e-6);
        }
        assertTrue(model.liningFailed(params), "A red-brick kiln under the bellows does not last");
        assertEquals(0, model.liningLeft(params), EPS);
        model.reline();
        assertEquals(1.0, model.liningLeft(params), EPS);
        // 烧木柴热不到红砖的极限，炉衬不损耗。
        FurnaceModel careful = new FurnaceModel();
        careful.setFuel(FurnaceFuel.FIREWOOD, 50);
        careful.ignite();
        for (int second = 0; second < 600; second++) careful.step(params, true);
        assertEquals(0, careful.liningWear(), EPS);
    }

    @Test
    void onlySlagOfTheOppositeChemistryEatsTheLining() {
        Mixture basic = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_OXIDE, 10).plus(TRTRSubstances.SILICA, 4);
        Mixture acid = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 10).plus(TRTRSubstances.CALCIUM_OXIDE, 4);
        assertTrue(wearAfter(Cell.Lining.ACIDIC, basic, 11) > 0);
        assertEquals(0, wearAfter(Cell.Lining.BASIC, basic, 11), EPS);
        assertTrue(wearAfter(Cell.Lining.BASIC, acid, 11) > 0);
        assertEquals(0, wearAfter(Cell.Lining.ACIDIC, acid, 11), EPS);
        assertEquals(0, wearAfter(Cell.Lining.ACIDIC, basic, 3), EPS, "a lime kiln is too cool for its lime to attack the brick");
    }

    private static double wearAfter(Cell.Lining lining, Mixture contents, int height) {
        FurnaceParams params = FurnaceParams.masonry(scan(height, 2100, lining, true, false, 0)).blast(true).build();
        FurnaceModel model = new FurnaceModel();
        model.setFuel(FurnaceFuel.CHARCOAL, 200);
        model.ignite();
        model.setContents(contents);
        for (int second = 0; second < 900; second++) {
            if (height > 3 && second % FurnaceModel.BLAST_PER_PUMP == 0) model.pump();
            model.step(params, true);
        }
        return model.liningWear();
    }

    @Test
    void gasesLeaveAnOpenFurnaceAndStayInASealedOne() {
        ReactionRegistry lime = new ReactionRegistry().register(TRTRReactions.LIME_CALCINATION);
        Mixture stone = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, 5);
        for (boolean sealed : new boolean[] {false, true}) {
            FurnaceParams params = FurnaceParams.builder().reactions(lime).sealed(sealed).build();
            FurnaceModel model = new FurnaceModel();
            for (int i = 0; i < 12; i++) model.addFuel(FurnaceFuel.CHARCOAL, params);
            model.ignite();
            model.charge(stone, params);
            double vented = 0;
            for (int second = 0; second < 200; second++) {
                model.step(params, false);
                vented += model.offGas().amountOf(TRTRSubstances.CARBON_DIOXIDE);
            }
            assertEquals(5, model.contents().amountOf(TRTRSubstances.CALCIUM_OXIDE), EPS);
            assertEquals(sealed ? 0 : 5, vented, EPS);
            assertEquals(sealed ? 5 : 0, model.contents().amountOf(TRTRSubstances.CARBON_DIOXIDE), EPS);
            assertEquals(5, model.phase(Substance.Phase.SOLID).totalMoles(), EPS);
            assertEquals(sealed ? 5 : 0, model.phase(Substance.Phase.GAS).totalMoles(), EPS);
        }
    }

    @Test
    void chargeRespectsCapacityAndTakeIsProportional() {
        FurnaceParams params = FurnaceParams.builder().contentsCapacity(20).build();
        FurnaceModel model = new FurnaceModel();
        Mixture part = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 9).plus(TRTRSubstances.HEMATITE, 1);
        assertTrue(model.charge(part, params));
        assertTrue(model.charge(part, params));
        assertFalse(model.charge(part, params));
        Mixture taken = model.take(5);
        assertEquals(4.5, taken.amountOf(TRTRSubstances.SILICA), EPS);
        assertEquals(0.5, taken.amountOf(TRTRSubstances.HEMATITE), EPS);
        assertEquals(15, model.contents().totalMoles(), EPS);
        assertEquals(15, model.take(100).totalMoles(), EPS);
        assertTrue(model.contents().isEmpty());
        assertTrue(model.take(1).isEmpty());
    }

    /** 燃料的热值和反应的热是同一本账：碳、氢、一氧化碳、甲烷烧掉放的热，和它们的生成焓对得上；查不到的物质不冒充有热。 */
    @Test
    void fuelsAndReactionsReadTheSameHeats() {
        for (Substance fuel : new Substance[] {TRTRSubstances.CARBON, TRTRSubstances.HYDROGEN, TRTRSubstances.CARBON_MONOXIDE, com.trtr.chem.IronworksChemistry.METHANE,
                TRTRSubstances.CELLULOSE}) {
            Mixture before = Mixture.of(Heat.AMBIENT_K, fuel, 1).plus(TRTRSubstances.OXYGEN, 10), burnt = Mixture.empty(Heat.AMBIENT_K);
            var atoms = fuel.formula().atoms();
            double carbon = atoms.getOrDefault(com.trtr.chem.Element.C, 0), water = atoms.getOrDefault(com.trtr.chem.Element.H, 0) / 2.0;
            burnt = burnt.plus(TRTRSubstances.CARBON_DIOXIDE, carbon).plus(TRTRSubstances.WATER, water)
                    .plus(TRTRSubstances.OXYGEN, 10 - carbon - water / 2 + atoms.getOrDefault(com.trtr.chem.Element.O, 0) / 2.0);
            double burns = Combustion.joules(Mixture.of(Heat.AMBIENT_K, fuel, 1));
            assertEquals(burns, -com.trtr.chem.Enthalpies.absorbed(before, burnt), 0.01 * burns, fuel.id());
        }
        assertTrue(TRTRReactions.LIME_CALCINATION.absorbsJoules() > 170e3 && com.trtr.chem.LateChemReactions.CARBORUNDUM.absorbsJoules() > 600e3, "Lime and carborundum take heat in");
        assertEquals(0, com.trtr.chem.LeadSilverReactions.BRASS_ALLOYING.absorbsJoules(), 1e-9);
    }
}
