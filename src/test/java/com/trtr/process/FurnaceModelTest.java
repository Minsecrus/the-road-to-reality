package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Function;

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
 * 通用炉窑模型（docs/018、025）。前半证明 M2 的陶窑和坩埚炉是它的固定参数特例：
 * 与 ThermalBlockEntity + Heat + Crucible/KilnRules 逐秒比对；后半是自由砌筑炉的参考值。
 */
class FurnaceModelTest {
    private static final double EPS = 1e-9;

    /** ThermalBlockEntity.stepSecond 的燃料与温度逻辑，原样照搬，作为比对基准。 */
    private static final class Reference {
        double temperature = Heat.AMBIENT_K;
        int firewood, charcoal, burnLeft;
        Heat.Fuel burning;
        boolean lit;

        void step(Function<Heat.Fuel, Double> target) {
            if (lit) {
                if (burning == null) {
                    if (charcoal > 0) {
                        charcoal--;
                        burning = Heat.Fuel.CHARCOAL;
                    } else if (firewood > 0) {
                        firewood--;
                        burning = Heat.Fuel.FIREWOOD;
                    }
                    burnLeft = burning == null ? 0 : burning.burnSeconds();
                }
                if (burning == null) {
                    lit = false;
                }
            }
            temperature = Heat.step(temperature, target.apply(lit ? burning : null));
            if (burning != null && --burnLeft <= 0) {
                burning = null;
            }
        }
    }

    private static void load(FurnaceModel model, Reference reference, FurnaceParams params, int firewood, int charcoal) {
        for (int i = 0; i < firewood; i++) assertTrue(model.addFuel(FurnaceFuel.FIREWOOD, params));
        for (int i = 0; i < charcoal; i++) assertTrue(model.addFuel(FurnaceFuel.CHARCOAL, params));
        reference.firewood = firewood;
        reference.charcoal = charcoal;
        reference.lit = true;
        assertTrue(model.ignite());
    }

    private static void assertSame(Mixture expected, Mixture actual, String message) {
        assertEquals(expected.components(), actual.components(), message);
        for (Substance substance : expected.components()) {
            assertEquals(expected.amountOf(substance), actual.amountOf(substance), EPS, message + " " + substance);
        }
    }

    private static MasonryScan scan(int height, double ratingK, Cell.Lining lining, boolean mortared, boolean doubleWalled,
            int openings) {
        MasonryScan.Pos origin = new MasonryScan.Pos(0, 0, 0);
        return new MasonryScan(MasonryScan.Failure.NONE, null, origin, height, height, 1, 1, 1, List.of(), openings, 1,
                4 * height + 1, 4 * height + 2, ratingK, lining, mortared, doubleWalled, origin, origin, List.of(), List.of());
    }

    private static FurnaceParams kiln(int height, boolean mortared) {
        return FurnaceParams.masonry(scan(height, 1500, Cell.Lining.ACIDIC, mortared, false, 0)).blast(true).build();
    }

    // ---- M2 equivalence

    @Test
    void potteryKilnIsAFixedParameterCase() {
        for (int chimney = 0; chimney <= 5; chimney++) {
            for (int[] fuel : new int[][] {{3, 0}, {0, 2}, {2, 1}}) {
                int height = chimney;
                FurnaceParams params = FurnaceParams.potteryKiln(chimney);
                FurnaceModel model = new FurnaceModel();
                Reference reference = new Reference();
                load(model, reference, params, fuel[0], fuel[1]);
                for (int second = 0; second < 400; second++) {
                    model.step(params, true);
                    reference.step(burning -> Heat.kilnTarget(burning, height));
                    assertEquals(reference.temperature, model.temperature(), EPS, "chimney " + chimney + " second " + second);
                    assertEquals(reference.lit, model.isLit());
                }
                assertFalse(model.isLit());
            }
        }
    }

    @Test
    void potteryKilnReachesTheDocumentedTemperatures() {
        // docs/012: 木柴加三节烟囱得 1270 K，木炭不加烟囱得 1300 K。
        assertEquals(1270, FurnaceParams.potteryKiln(3).targetK(FurnaceFuel.FIREWOOD, false), EPS);
        assertEquals(1270, FurnaceParams.potteryKiln(7).targetK(FurnaceFuel.FIREWOOD, false), EPS);
        assertEquals(1300, FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.CHARCOAL, false), EPS);
        assertEquals(1420, FurnaceParams.potteryKiln(3).targetK(FurnaceFuel.CHARCOAL, false), EPS);
        // The pottery kiln takes no blast.
        assertEquals(1300, FurnaceParams.potteryKiln(0).targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(Heat.AMBIENT_K, FurnaceParams.potteryKiln(3).targetK(null, false), EPS);
    }

    @Test
    void potteryKilnChemistryMatchesKilnRules() {
        FurnaceParams params = FurnaceParams.potteryKiln(0);
        for (Mixture charge : List.of(Ores.malachite(Ores.Grade.MEDIUM), Ores.chalcocite(),
                Mixture.of(Heat.AMBIENT_K, TRTRSubstances.KAOLINITE, 3))) {
            FurnaceModel model = new FurnaceModel();
            Reference reference = new Reference();
            load(model, reference, params, 0, 2);
            assertTrue(model.charge(charge, params));
            Mixture expected = charge;
            for (int second = 0; second < 150; second++) {
                model.step(params, true);
                reference.step(burning -> Heat.kilnTarget(burning, 0));
                expected = KilnRules.fire(expected, reference.temperature);
                assertSame(expected, model.contents(), "second " + second);
            }
            assertFalse(model.contents().contains(TRTRSubstances.MALACHITE));
            assertFalse(model.contents().contains(TRTRSubstances.CHALCOCITE));
        }
    }

    @Test
    void crucibleFurnaceIsAFixedParameterCase() {
        // docs/012 配炭：中品位精矿 2 : 木炭 1，木炭加鼓风，熔清后开盖吹炼。
        FurnaceParams params = FurnaceParams.crucibleFurnace();
        Mixture concentrate = OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
        Mixture charge = concentrate.scaled(2).plus(TRTRSubstances.CARBON, 10);
        FurnaceModel model = new FurnaceModel();
        Reference reference = new Reference();
        Crucible crucible = new Crucible();
        load(model, reference, params, 1, 4);
        assertTrue(model.charge(charge, params));
        assertTrue(crucible.add(charge));
        int blast = 0;
        for (int second = 0; second < 420; second++) {
            if (second % 5 == 0 && second < 300) {
                model.pump();
                blast = Math.min(10, blast + 5);
            }
            boolean lidOpen = second >= 200 && second < 204;
            model.step(params, lidOpen);
            boolean blowing = blast > 0;
            reference.step(burning -> Heat.furnaceTarget(burning, blowing));
            if (blast > 0) blast--;
            crucible.step(reference.temperature, lidOpen);
            assertEquals(reference.temperature, model.temperature(), EPS, "second " + second);
            assertEquals(blast, model.blastSeconds());
            assertSame(crucible.contents(), model.contents(), "second " + second);
        }
        // The same numbers the M2 tests assert on the Crucible: all copper reduced, some iron went in and was blown out.
        assertTrue(model.contents().amountOf(TRTRSubstances.COPPER) > 17.5, "copper " + model.contents().amountOf(TRTRSubstances.COPPER));
        assertFalse(model.contents().contains(TRTRSubstances.CARBON));
    }

    @Test
    void crucibleFurnaceReachesTheDocumentedTemperatures() {
        // docs/012: 木柴鼓风 1250 K，木炭自然燃烧 1300 K，木炭鼓风 1550 K。
        FurnaceParams params = FurnaceParams.crucibleFurnace();
        assertEquals(1250, params.targetK(FurnaceFuel.FIREWOOD, true), EPS);
        assertEquals(1150, params.targetK(FurnaceFuel.FIREWOOD, false), EPS);
        assertEquals(1300, params.targetK(FurnaceFuel.CHARCOAL, false), EPS);
        assertEquals(1550, params.targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(Crucible.CAPACITY_MOL, params.contentsCapacityMol());
        assertEquals(Crucible.AIR_PER_STEP_MOL, params.chargeOxygenMol(true));
        assertEquals(0, params.chargeOxygenMol(false));
    }

    @Test
    void fuelTableMatchesHeat() {
        for (Heat.Fuel fuel : Heat.Fuel.values()) {
            FurnaceFuel mapped = FurnaceFuel.of(fuel);
            assertEquals(fuel.burnSeconds(), mapped.burnSeconds());
            assertEquals(fuel.flameK(), mapped.flameK());
            assertEquals(fuel.blastBonusK(), mapped.blastBonusK());
            assertEquals(mapped, FurnaceFuel.byId(mapped.id()));
        }
        assertNull(FurnaceFuel.of(null));
        assertEquals(10, FurnaceFuel.CHARCOAL.carbonMol());
        assertEquals(12, FurnaceFuel.FIREWOOD.carbonMol());
    }

    // ---- fuel bed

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
        for (int second = 1; second < 90; second++) model.step(params, true);
        assertEquals(1, model.burntCount(FurnaceFuel.CHARCOAL));
        model.step(params, true);
        assertEquals(FurnaceFuel.FIREWOOD, model.burning());
        for (int second = 0; second < 40; second++) model.step(params, true);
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

    // ---- free-form masonry reference values (docs/025)

    @Test
    void shaftHeightAddsDraughtUpToTheFuelLimit() {
        // 木炭 1300 K，每格 +40 K，最多 8 格；木柴 1150 K，最多 4 格。
        double[] charcoal = {1340, 1380, 1420, 1460, 1500, 1540, 1580, 1620, 1620, 1620};
        double[] firewood = {1190, 1230, 1270, 1310, 1310, 1310, 1310, 1310, 1310, 1310};
        for (int height = 1; height <= 10; height++) {
            FurnaceParams params = kiln(height, true);
            assertEquals(charcoal[height - 1], params.targetK(FurnaceFuel.CHARCOAL, false), EPS, "charcoal " + height);
            assertEquals(firewood[height - 1], params.targetK(FurnaceFuel.FIREWOOD, false), EPS, "firewood " + height);
        }
    }

    @Test
    void dryLaidMasonryHalvesTheDraught() {
        // docs/013: 没有砂浆的砖炉算干砌，漏风，烟囱加成减半。
        assertEquals(1420, kiln(3, true).targetK(FurnaceFuel.CHARCOAL, false), EPS);
        assertEquals(1360, kiln(3, false).targetK(FurnaceFuel.CHARCOAL, false), EPS);
        // A dry three-high shaft still burns lime (1170 K); bricks for refractory need 1500 K and a mortared kiln.
        assertTrue(kiln(3, false).targetK(FurnaceFuel.CHARCOAL, false) > 1170);
        assertTrue(kiln(8, false).targetK(FurnaceFuel.CHARCOAL, false) < 1500);
        assertTrue(kiln(6, true).targetK(FurnaceFuel.CHARCOAL, false) > 1500);
    }

    @Test
    void blastIsCappedByTheFuelCeiling() {
        // 冷风极限：木炭 1750 K，木柴 1400 K。
        assertEquals(1670, kiln(3, true).targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(1710, kiln(4, true).targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(1750, kiln(5, true).targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(1750, kiln(8, true).targetK(FurnaceFuel.CHARCOAL, true), EPS);
        assertEquals(1370, kiln(3, true).targetK(FurnaceFuel.FIREWOOD, true), EPS);
        assertEquals(1400, kiln(4, true).targetK(FurnaceFuel.FIREWOOD, true), EPS);
        FurnaceParams noBlast = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, false, 0)).build();
        assertEquals(1420, noBlast.targetK(FurnaceFuel.CHARCOAL, true), EPS);
    }

    @Test
    void doubleWallsAndExtraOpeningsChangeTheHeatLoss() {
        // 散热 = 烟气 70% + 炉壁 30%；双层壁的炉壁份额减 30%；第一个开口之外每个 +5%。
        FurnaceParams single = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, false, 0)).build();
        FurnaceParams doubled = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, true, 0)).build();
        FurnaceParams holed = FurnaceParams.masonry(scan(3, 1500, Cell.Lining.ACIDIC, true, false, 2)).build();
        assertEquals(1.0, single.lossFactor(), EPS);
        assertEquals(0.91, doubled.lossFactor(), EPS);
        assertEquals(1.10, holed.lossFactor(), EPS);
        assertEquals(293 + (1300 - 293 + 120) / 0.91, doubled.targetK(FurnaceFuel.CHARCOAL, false), EPS);
        assertEquals(293 + (1300 - 293 + 120) / 1.10, holed.targetK(FurnaceFuel.CHARCOAL, false), EPS);
        assertTrue(doubled.targetK(FurnaceFuel.CHARCOAL, false) > single.targetK(FurnaceFuel.CHARCOAL, false));
        assertTrue(holed.targetK(FurnaceFuel.CHARCOAL, false) < single.targetK(FurnaceFuel.CHARCOAL, false));
    }

    @Test
    void deviceCeilingLimitsTheTarget() {
        FurnaceParams oven = FurnaceParams.builder().stack(0, 0).maxTarget(900).build();
        assertEquals(900, oven.targetK(FurnaceFuel.FIREWOOD, false), EPS);
        assertEquals(900, oven.targetK(FurnaceFuel.CHARCOAL, false), EPS);
    }

    // ---- lining

    @Test
    void liningWearsByTheOvershootAndFailsWhenSpent() {
        // 六格高的红砖窑：木炭 1540 K，超过红砖 1500 K 的耐温。
        FurnaceParams params = kiln(6, true);
        FurnaceModel model = new FurnaceModel();
        for (int i = 0; i < 16; i++) model.addFuel(FurnaceFuel.CHARCOAL, params);
        model.ignite();
        double expected = 0;
        int seconds = 0;
        while (!model.liningFailed(params) && seconds < 16 * 90) {
            model.step(params, true);
            seconds++;
            expected += Math.max(0, model.temperature() - 1500);
            assertEquals(expected, model.liningWear(), 1e-6);
        }
        assertTrue(model.liningFailed(params), "A red-brick kiln run at 1540 K does not last");
        assertEquals(0, model.liningLeft(params), EPS);
        // 超温 40 K 撑 5 分钟（升温阶段不算）。
        assertTrue(seconds > 300 && seconds < 420, "failed after " + seconds + " s");
        model.reline();
        assertEquals(1.0, model.liningLeft(params), EPS);
        // 五格高正好 1500 K：贴着上限但不超过，炉衬不损耗。
        FurnaceParams safe = kiln(5, true);
        FurnaceModel careful = new FurnaceModel();
        for (int i = 0; i < 16; i++) careful.addFuel(FurnaceFuel.CHARCOAL, safe);
        careful.ignite();
        for (int second = 0; second < 16 * 90; second++) careful.step(safe, true);
        assertEquals(0, careful.liningWear(), EPS);
    }

    private static double wearAfter(Cell.Lining lining, Mixture contents, int height) {
        FurnaceParams params = FurnaceParams.masonry(scan(height, 2100, lining, true, false, 0)).blast(true).build();
        FurnaceModel model = new FurnaceModel();
        for (int i = 0; i < 4; i++) model.addFuel(FurnaceFuel.CHARCOAL, params);
        model.ignite();
        model.setContents(contents);
        for (int second = 0; second < 300; second++) model.step(params, true);
        return model.liningWear();
    }

    @Test
    void slagEatsALiningOfTheOppositeChemistry() {
        Mixture basicCharge = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_OXIDE, 10).plus(TRTRSubstances.SILICA, 4);
        Mixture acidCharge = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 10).plus(TRTRSubstances.CALCIUM_OXIDE, 4);
        assertEquals(6, SlagChemistry.netBasicMol(basicCharge), EPS);
        assertEquals(-6, SlagChemistry.netBasicMol(acidCharge), EPS);
        assertEquals(6, SlagChemistry.attackMol(basicCharge, Cell.Lining.ACIDIC), EPS);
        assertEquals(0, SlagChemistry.attackMol(basicCharge, Cell.Lining.BASIC), EPS);
        assertEquals(6, SlagChemistry.attackMol(acidCharge, Cell.Lining.BASIC), EPS);
        assertEquals(0, SlagChemistry.attackMol(acidCharge, Cell.Lining.NEUTRAL), EPS);
        assertEquals(0, SlagChemistry.netBasicMol(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_SILICATE, 5)), EPS);
        // Eight high: 1620 K, above the 1500 K at which slag attacks.
        assertTrue(wearAfter(Cell.Lining.ACIDIC, basicCharge, 8) > 0);
        assertEquals(0, wearAfter(Cell.Lining.BASIC, basicCharge, 8), EPS);
        assertTrue(wearAfter(Cell.Lining.BASIC, acidCharge, 8) > 0);
        assertEquals(0, wearAfter(Cell.Lining.ACIDIC, acidCharge, 8), EPS);
        // Three high: 1420 K. A lime kiln does not eat its brick lining.
        assertEquals(0, wearAfter(Cell.Lining.ACIDIC, basicCharge, 3), EPS);
    }

    // ---- contents

    @Test
    void gasesLeaveAnOpenFurnaceAndStayInASealedOne() {
        ReactionRegistry lime = new ReactionRegistry().register(TRTRReactions.LIME_CALCINATION);
        Mixture stone = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, 5);
        for (boolean sealed : new boolean[] {false, true}) {
            FurnaceParams params = FurnaceParams.builder().stack(0, 0).reactions(lime).sealed(sealed).build();
            FurnaceModel model = new FurnaceModel();
            for (int i = 0; i < 3; i++) model.addFuel(FurnaceFuel.CHARCOAL, params);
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

    @Test
    void atmosphereFollowsAirAndCarbon() {
        FurnaceParams open = FurnaceParams.crucibleFurnace();
        FurnaceModel model = new FurnaceModel();
        model.setContents(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, 1));
        model.step(open, true);
        assertEquals(FurnaceModel.Atmosphere.OXIDIZING, model.atmosphere());
        model.step(open, false);
        assertEquals(FurnaceModel.Atmosphere.REDUCING, model.atmosphere());
        model.setContents(Mixture.empty(Heat.AMBIENT_K));
        model.step(open, false);
        assertEquals(FurnaceModel.Atmosphere.NEUTRAL, model.atmosphere());
    }
}
