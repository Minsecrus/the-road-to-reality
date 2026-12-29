package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Dressing.Feed;
import com.trtr.process.Dressing.Gravity;
import com.trtr.process.Dressing.Split;
import org.junit.jupiter.api.Test;

/** docs/019 三、选矿 的每张表对应一条断言。 */
class DressingRulesTest {
    private static final Substance GALENA = DressingSubstances.GALENA;
    private static final Substance SPHALERITE = DressingSubstances.SPHALERITE;
    private static final Substance CHALCOPYRITE = DressingSubstances.CHALCOPYRITE;
    private static final Substance SILICA = TRTRSubstances.SILICA;

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    /** 一块中品位黄铜矿石：Cu 6 mol（回收率的累积表）。 */
    private static Mixture chalcopyriteOre() {
        return mix(CHALCOPYRITE, 6, SILICA, 14);
    }

    private static void assertConserved(Mixture feed, Split split) {
        Mixture total = split.total();
        for (Substance substance : feed.components()) {
            assertEquals(feed.amountOf(substance), total.amountOf(substance), 1e-9, substance.id());
        }
    }

    @Test
    void substancesMatchTheTablesIn016() {
        for (Substance substance : DressingSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
        assertEquals(7.6, GALENA.density());
        assertEquals(4.1, SPHALERITE.density());
        assertEquals(4.2, CHALCOPYRITE.density());
        assertEquals(5.0, DressingSubstances.PYRITE.density());
    }

    @Test
    void gravityTable() {
        double[][] expected = {{0.95, 0.15}, {0.97, 0.10}, {0.92, 0.20}, {0.95, 0.08}, {0.96, 0.06}, {0.97, 0.03}};
        Mixture ore = mix(GALENA, 10, SILICA, 10);
        for (Gravity device : Gravity.values()) {
            Split split = Dressing.gravity(Feed.of(ore, GrainSize.MEDIUM), device);
            double[] row = expected[device.ordinal()];
            assertEquals(row[0] * 10, split.concentrate().amountOf(GALENA), 1e-9, device + " heavy");
            assertEquals(row[1] * 10, split.concentrate().amountOf(SILICA), 1e-9, device + " light");
            assertEquals((1 - row[0]) * 10, split.tailings().amountOf(GALENA), 1e-9, device + " heavy to tailings");
            assertTrue(split.lost().isEmpty(), "medium grain loses nothing to the water");
            assertConserved(ore, split);
        }
    }

    @Test
    void sieveOnCoarseMassiveOreIsTheM2Wash() {
        Mixture ore = Ores.malachite(Ores.Grade.MEDIUM);
        assertEquals(GrainSize.COARSE, Dressing.liberationOf(ore));
        Mixture washed = Dressing.gravity(Feed.of(ore, GrainSize.COARSE), Gravity.SIEVE).concentrate();
        assertTrue(KilnRules.sameComposition(OreDressing.wash(ore), washed));
        assertEquals(GrainSize.COARSE, Dressing.liberationOf(Ores.chalcocite()));
    }

    @Test
    void panKeepsOnlyTheVeryHeavy() {
        Mixture sand = mix(GALENA, 1, TRTRSubstances.MALACHITE, 1, SILICA, 1);
        Mixture panned = Dressing.gravity(Feed.of(sand, GrainSize.MEDIUM), Gravity.PAN).concentrate();
        assertEquals(0.97, panned.amountOf(GALENA), 1e-9);
        assertEquals(0.10, panned.amountOf(TRTRSubstances.MALACHITE), 1e-9, "malachite (4.0) is not heavy enough for the pan");
        assertEquals(0.10, panned.amountOf(SILICA), 1e-9);
    }

    @Test
    void shakingTableSplitsGalenaFromSphalerite() {
        Mixture ore = mix(GALENA, 5, SPHALERITE, 5, SILICA, 10);
        Feed feed = Feed.of(ore, GrainSize.MEDIUM);
        Split bulk = Dressing.gravity(feed, Gravity.SHAKING_TABLE);
        assertEquals(4.85, bulk.concentrate().amountOf(GALENA), 1e-9);
        assertEquals(4.85, bulk.concentrate().amountOf(SPHALERITE), 1e-9, "at the default cut both are heavy");
        Split lead = Dressing.gravity(feed, Gravity.SHAKING_TABLE, Dressing.GALENA_SPHALERITE_CUT);
        assertEquals(4.85, lead.concentrate().amountOf(GALENA), 1e-9);
        assertEquals(0.15, lead.concentrate().amountOf(SPHALERITE), 1e-9, "at 5.5 sphalerite (4.1) goes with the light");
        assertEquals(4.85, lead.tailings().amountOf(SPHALERITE), 1e-9, "and can be recovered from the tailings");
        // 第二遍：尾矿回到默认分界，闪锌矿与石英分开（尾矿再选打折）。
        Split zinc = Dressing.gravity(new Feed(lead.tailings(), GrainSize.MEDIUM, true), Gravity.SHAKING_TABLE);
        assertEquals(4.85 * 0.97 * Dressing.TAILINGS_RETREAT, zinc.concentrate().amountOf(SPHALERITE), 1e-9);
        assertTrue(zinc.concentrate().purityOf(SPHALERITE) > 0.9);
    }

    @Test
    void handPicking() {
        Mixture chunk = chalcopyriteOre();
        Split split = Dressing.handPick(chunk);
        assertEquals(6 * 0.98, split.concentrate().amountOf(CHALCOPYRITE), 1e-9);
        assertEquals(14 * 0.70, split.concentrate().amountOf(SILICA), 1e-9);
        assertEquals(14 * 0.30, split.tailings().amountOf(SILICA), 1e-9);
        assertConserved(chunk, split);
    }

    @Test
    void coarseGrainSeparatesBadlyUntilLiberated() {
        Mixture ore = chalcopyriteOre();
        assertEquals(GrainSize.MEDIUM, Dressing.liberationOf(ore));
        assertFalse(Dressing.liberated(ore, GrainSize.COARSE));
        Split coarse = Dressing.gravity(Feed.of(ore, GrainSize.COARSE), Gravity.SLUICE);
        Split medium = Dressing.gravity(Feed.of(ore, GrainSize.MEDIUM), Gravity.SLUICE);
        assertEquals(6 * 0.74, coarse.concentrate().amountOf(CHALCOPYRITE), 1e-9, "locked: halfway from 92% to the 56% midpoint");
        assertEquals(14 * 0.38, coarse.concentrate().amountOf(SILICA), 1e-9);
        assertTrue(coarse.concentrate().purityOf(CHALCOPYRITE) < medium.concentrate().purityOf(CHALCOPYRITE));
        assertTrue(coarse.concentrate().amountOf(CHALCOPYRITE) < medium.concentrate().amountOf(CHALCOPYRITE));
        // 条带状铁矿要磨细。
        Mixture banded = mix(TRTRSubstances.MAGNETITE, 4, SILICA, 12);
        assertEquals(GrainSize.FINE, Dressing.liberationOf(banded));
        assertFalse(Dressing.liberated(banded, GrainSize.MEDIUM));
        assertTrue(Dressing.liberated(banded, GrainSize.FINE));
    }

    @Test
    void finesLoseEightPercentPerWetStep() {
        Mixture ore = chalcopyriteOre();
        Split fine = Dressing.gravity(Feed.of(ore, GrainSize.FINE), Gravity.JIG);
        assertEquals(6 * 0.08, fine.lost().amountOf(CHALCOPYRITE), 1e-9);
        assertEquals(14 * 0.08, fine.lost().amountOf(SILICA), 1e-9);
        assertEquals(6 * 0.92 * 0.96, fine.concentrate().amountOf(CHALCOPYRITE), 1e-9);
        assertConserved(ore, fine);
        Split twice = Dressing.gravity(Feed.of(fine.concentrate(), GrainSize.FINE), Gravity.JIG);
        assertEquals(6 * Math.pow(0.92 * 0.96, 2), twice.concentrate().amountOf(CHALCOPYRITE), 1e-9, "every wet step costs again");
        assertEquals(0, GrainSize.MEDIUM.wetLoss());
        assertEquals(0, GrainSize.COARSE.wetLoss());
    }

    @Test
    void grainSizeOrderingAndReactionSpeed() {
        assertTrue(GrainSize.FINE.atOrFinerThan(GrainSize.MEDIUM) && !GrainSize.COARSE.atOrFinerThan(GrainSize.MEDIUM));
        assertEquals(GrainSize.FINE, GrainSize.MEDIUM.finest(GrainSize.FINE));
        assertEquals(GrainSize.MEDIUM, GrainSize.MEDIUM.finest(GrainSize.COARSE), "crushing never coarsens");
        assertTrue(GrainSize.COARSE.reactionRate() < GrainSize.MEDIUM.reactionRate()
                && GrainSize.MEDIUM.reactionRate() < GrainSize.FINE.reactionRate());
        assertTrue(Roasting.heapSeconds(GrainSize.FINE) < Roasting.heapSeconds(GrainSize.COARSE));
    }

    @Test
    void magneticSeparation() {
        Mixture ore = mix(TRTRSubstances.MAGNETITE, 4, TRTRSubstances.HEMATITE, 2, SILICA, 12);
        Split split = Dressing.magnetic(Feed.of(ore, GrainSize.FINE), Dressing.Magnet.ELECTROMAGNET);
        assertEquals(4 * 0.95, split.concentrate().amountOf(TRTRSubstances.MAGNETITE), 1e-9);
        assertEquals(2 * 0.05, split.concentrate().amountOf(TRTRSubstances.HEMATITE), 1e-9, "hematite is not magnetic until roasted");
        assertEquals(12 * 0.05, split.concentrate().amountOf(SILICA), 1e-9);
        assertTrue(split.lost().isEmpty(), "a dry process");
        assertConserved(ore, split);
        Split hand = Dressing.magnetic(Feed.of(ore, GrainSize.FINE), Dressing.Magnet.LODESTONE);
        assertTrue(hand.concentrate().amountOf(TRTRSubstances.MAGNETITE) < split.concentrate().amountOf(TRTRSubstances.MAGNETITE));
        Split locked = Dressing.magnetic(Feed.of(ore, GrainSize.COARSE), Dressing.Magnet.ELECTROMAGNET);
        assertTrue(locked.concentrate().purityOf(TRTRSubstances.MAGNETITE) < split.concentrate().purityOf(TRTRSubstances.MAGNETITE));
        assertFalse(Dressing.hasMagnetic(chalcopyriteOre()));
    }

    @Test
    void magnetisingRoastMakesHematiteMagnetic() {
        Mixture ore = mix(TRTRSubstances.HEMATITE, 6, SILICA, 10, TRTRSubstances.CARBON, 4);
        assertTrue(KilnRules.sameComposition(ore, Roasting.magnetise(ore, 650)), "too cold");
        Mixture roasted = Roasting.magnetise(ore, 800);
        assertEquals(4, roasted.amountOf(TRTRSubstances.MAGNETITE), 1e-9, "6 Fe2O3 -> 4 Fe3O4");
        assertEquals(0, roasted.amountOf(TRTRSubstances.HEMATITE), 1e-9);
        assertEquals(0, roasted.amountOf(TRTRSubstances.CARBON), 1e-9);
        Mixture starved = Roasting.magnetise(mix(TRTRSubstances.HEMATITE, 12, TRTRSubstances.CARBON, 1), 800);
        assertEquals(6, starved.amountOf(TRTRSubstances.HEMATITE), 1e-9, "one carbon carries six hematite");
        Split split = Dressing.magnetic(Feed.of(roasted, GrainSize.FINE), Dressing.Magnet.ELECTROMAGNET);
        assertEquals(3.8, split.concentrate().amountOf(TRTRSubstances.MAGNETITE), 1e-9);
    }

    @Test
    void flotation() {
        Mixture ore = mix(CHALCOPYRITE, 1, TRTRSubstances.HEMATITE, 2, SILICA, 97);
        Split coarse = Dressing.flotation(Feed.of(ore, GrainSize.MEDIUM));
        assertTrue(coarse.concentrate().isEmpty(), "only fines float");
        Split split = Dressing.flotation(Feed.of(ore, GrainSize.FINE));
        assertEquals(0.92, split.concentrate().amountOf(CHALCOPYRITE), 1e-9);
        assertEquals(2 * 0.06, split.concentrate().amountOf(TRTRSubstances.HEMATITE), 1e-9, "oxides sink");
        assertEquals(97 * 0.06, split.concentrate().amountOf(SILICA), 1e-9);
        assertTrue(split.lost().isEmpty());
        assertTrue(split.concentrate().purityOf(CHALCOPYRITE) > 10 * ore.purityOf(CHALCOPYRITE), "1% porphyry ore becomes workable");
        assertTrue(Dressing.isSulfide(GALENA) && Dressing.isSulfide(TRTRSubstances.CHALCOCITE));
        assertFalse(Dressing.isSulfide(TRTRSubstances.MALACHITE) || Dressing.isSulfide(SILICA));
    }

    @Test
    void sluiceLength() {
        assertEquals(0, Dressing.sluiceEfficiency(0));
        assertEquals(1.0, Dressing.sluiceEfficiency(3), 1e-12);
        assertEquals(1.0, Dressing.sluiceEfficiency(8), 1e-12, "more length adds riffle room, not sharpness");
        assertTrue(Dressing.sluiceEfficiency(1) < Dressing.sluiceEfficiency(2) && Dressing.sluiceEfficiency(2) < 1);
        assertEquals(1 - Math.cbrt(0.08), Dressing.sluiceEfficiency(1) * 0.92, 1e-12);
    }

    /** 回收率的累积：手选 → 捣到中粒 → 溜槽 → 尾矿再选并入 → 焙烧，铜约 95%，脉石约 21%。 */
    @Test
    void cumulativeRecoveryOfAMediumChalcopyriteOre() {
        Mixture ore = chalcopyriteOre();
        Mixture picked = Dressing.handPick(ore).concentrate();
        assertEquals(0.98, picked.amountOf(CHALCOPYRITE) / 6, 1e-9);
        assertEquals(0.70, picked.amountOf(SILICA) / 14, 1e-9);
        // 捣碎到中粒：成分不变。
        Split first = Dressing.gravity(Feed.of(picked, GrainSize.MEDIUM), Gravity.SLUICE);
        assertEquals(0.92, first.concentrate().amountOf(CHALCOPYRITE) / picked.amountOf(CHALCOPYRITE), 1e-9);
        assertEquals(0.20, first.concentrate().amountOf(SILICA) / picked.amountOf(SILICA), 1e-9);
        Split second = Dressing.gravity(new Feed(first.tailings(), GrainSize.MEDIUM, true), Gravity.SLUICE);
        Mixture concentrate = first.concentrate().plusAll(second.concentrate());
        assertEquals(0.97, concentrate.amountOf(CHALCOPYRITE) / picked.amountOf(CHALCOPYRITE), 0.005, "sluice plus retreated tailings");
        assertEquals(0.30, concentrate.amountOf(SILICA) / picked.amountOf(SILICA), 0.01);
        assertEquals(0.95, concentrate.amountOf(CHALCOPYRITE) / 6, 0.005, "copper kept overall");
        assertEquals(0.21, concentrate.amountOf(SILICA) / 14, 0.01, "gangue kept overall");
        // 焙烧不丢铜：每 mol 黄铜矿变 1 mol CuO。
        Roasting.Roast roast = Roasting.fire(concentrate, 1000);
        assertEquals(concentrate.amountOf(CHALCOPYRITE), roast.solids().amountOf(TRTRSubstances.COPPER_OXIDE), 1e-9);
        assertEquals(concentrate.amountOf(SILICA), roast.solids().amountOf(SILICA), 1e-9);
        assertEquals(2 * concentrate.amountOf(CHALCOPYRITE), roast.sulfurDioxide(), 1e-9);
        // 早期溜槽的尾矿里还有约 8% 的金属。
        assertEquals(0.08, first.tailings().amountOf(CHALCOPYRITE) / picked.amountOf(CHALCOPYRITE), 1e-9);
    }

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void roastingReactionsConserveAtoms() {
        for (Reaction reaction : Roasting.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
    }

    @Test
    void kilnRoastingFollowsTheTemperatureWindows() {
        Mixture ore = mix(GALENA, 2, SPHALERITE, 2, DressingSubstances.PYRITE, 4, SILICA, 5);
        Roasting.Roast cool = Roasting.fire(ore, 800);
        assertEquals(2, cool.solids().amountOf(GALENA), 1e-9, "galena needs 900 K");
        assertEquals(2, cool.solids().amountOf(TRTRSubstances.HEMATITE), 1e-9, "pyrite goes at 700 K");
        assertEquals(8, cool.sulfurDioxide(), 1e-9);
        Roasting.Roast mid = Roasting.fire(ore, 1000);
        assertEquals(2, mid.solids().amountOf(DressingSubstances.LITHARGE), 1e-9);
        assertEquals(2, mid.solids().amountOf(SPHALERITE), 1e-9, "sphalerite needs 1100 K");
        Roasting.Roast hot = Roasting.fire(ore, 1150);
        assertEquals(2, hot.solids().amountOf(DressingSubstances.ZINC_OXIDE), 1e-9);
        assertEquals(2, hot.solids().amountOf(GALENA), 1e-9, "above 1100 K galena no longer roasts cleanly");
        assertTrue(Roasting.hasNewSulfide(ore) && !Roasting.hasNewSulfide(Ores.chalcocite()));
        // 已有的窑内反应照旧。
        Roasting.Roast old = Roasting.fire(Ores.chalcocite(), 1000);
        assertTrue(KilnRules.sameComposition(KilnRules.fire(Ores.chalcocite(), 1000).atTemperature(Heat.AMBIENT_K), old.solids()));
    }

    @Test
    void heapRoastingIsIncompleteAndSmoky() {
        Mixture ore = chalcopyriteOre();
        Roasting.Roast heap = Roasting.heap(ore);
        assertEquals(6 * 0.15, heap.solids().amountOf(CHALCOPYRITE), 1e-9, "the crust stays raw");
        assertEquals(6 * 0.85, heap.solids().amountOf(TRTRSubstances.COPPER_OXIDE), 1e-9);
        assertEquals(12 * 0.85, heap.sulfurDioxide(), 1e-9);
        assertEquals(14, heap.solids().amountOf(SILICA), 1e-9);
        assertEquals(2, Roasting.heap(mix(SPHALERITE, 2)).solids().amountOf(SPHALERITE), 1e-9, "a heap never reaches 1100 K");
        assertEquals(1, Roasting.heapFirewoodNeeded(1));
        assertEquals(1, Roasting.heapFirewoodNeeded(4));
        assertEquals(2, Roasting.heapFirewoodNeeded(5));
        assertEquals(4, Roasting.heapFirewoodNeeded(16));
    }
}
