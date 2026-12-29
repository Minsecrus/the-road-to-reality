package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BloomeryRules.Kind;
import com.trtr.process.BloomeryRules.Outcome;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

/**
 * 块炼竖炉（docs/013 M3b）。标准装料：预热 60 秒，料柱装满（每层 1 炭 + 1 焙烧富矿），一只风箱不停，
 * 渣面过七成就放渣，直到料层走完。每张参考值表对应一组断言；容差写在断言里。
 */
class BloomeryRulesTest {
    private static final Mixture CHARCOAL = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL);
    private static final FurnaceParams BASE = FurnaceParams.builder().build();

    /** 一炉：charge 负责把料装满；tap 为假时从不放渣。返回走完（或堵死）的炉子。 */
    private static final class Run {
        final ShaftFurnace shaft = new ShaftFurnace();
        final FurnaceModel model = new FurnaceModel();
        Mixture pig = Mixture.empty(Heat.AMBIENT_K);
        int seconds;

        Run preheat(int height) {
            assertTrue(shaft.charge(CHARCOAL, height));
            shaft.beforeStep(model);
            assertTrue(model.ignite());
            for (int i = 0; i < 60; i++) shaft.second(model, BASE);
            return this;
        }

        /** 按 fuel 炭 : ore 矿装满；3:2 是 (2 炭 + 1 矿)、(1 炭 + 1 矿) 两种料层交替。 */
        Run fill(int height, int fuel, int ore, Mixture orePiece, Mixture flux) {
            boolean full = false;
            for (int guard = 0; !full && guard < 200; guard++) {
                if (fuel == 3 && ore == 2) {
                    full = !(shaft.charge(CHARCOAL, height) && shaft.charge(CHARCOAL, height) && shaft.charge(orePiece, height)
                            && shaft.charge(CHARCOAL, height) && shaft.charge(orePiece, height));
                } else {
                    for (int i = 0; i < fuel && !full; i++) full = !shaft.charge(CHARCOAL, height);
                    for (int i = 0; i < ore && !full; i++) full = !shaft.charge(orePiece, height);
                }
                if (!full && flux != null) shaft.charge(flux, height);
            }
            return this;
        }

        Run blow(int bellows, boolean tap) {
            int limit = seconds + 3000;
            while (shaft.layerCount() > 0 && seconds < limit) {
                if (seconds % FurnaceModel.BLAST_PER_PUMP == 0) {
                    for (int tuyere = 0; tuyere < bellows; tuyere++) shaft.pump(tuyere);
                }
                shaft.second(model, BASE);
                if (tap && shaft.slagLevel() > 0.7) {
                    shaft.tapSlag();
                    pig = pig.plusAll(shaft.tapMelt());
                }
                seconds++;
            }
            return this;
        }
    }

    private static ShaftFurnace standard(int height, int fuel, int ore, Mixture orePiece, Mixture flux, int bellows) {
        return new Run().preheat(height).fill(height, fuel, ore, orePiece, flux).blow(bellows, true).shaft;
    }

    private static ShaftFurnace standard(int height, Mixture orePiece, Mixture flux) {
        return standard(height, 1, 1, orePiece, flux, 1);
    }

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    // ---- chemistry

    @Test
    void everyReactionConservesAtomsAndSubstancesAreRegistered() {
        for (Reaction reaction : IronChemistry.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
        for (Substance substance : IronChemistry.substances()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
        // Thresholds of the three indirect steps and of slag formation, as in docs/013 原理.
        assertEquals(700, IronChemistry.HEMATITE_TO_MAGNETITE.condition().minTempK());
        assertEquals(850, IronChemistry.MAGNETITE_TO_WUSTITE.condition().minTempK());
        assertEquals(1000, IronChemistry.WUSTITE_REDUCTION.condition().minTempK());
        assertEquals(1450, IronChemistry.FAYALITE_FORMATION.condition().minTempK());
        assertEquals(1500, IronChemistry.FAYALITE_FLUXING.condition().minTempK());
    }

    // ---- 竖炉参数表

    @Test
    void tuyereAndShaftTemperatures() {
        assertEquals(1300, BloomeryRules.tuyereK(0), 1e-9, "no blast: a charcoal fire");
        assertEquals(1550, BloomeryRules.tuyereK(1), 1e-9);
        assertEquals(1600, BloomeryRules.tuyereK(2), 1e-9);
        assertEquals(1650, BloomeryRules.tuyereK(3), 1e-9);
        assertEquals(1700, BloomeryRules.tuyereK(4), 1e-9);
        assertEquals(1700, BloomeryRules.tuyereK(6), 1e-9, "capped");
        // 250 K per block upward, four layers to a block.
        assertEquals(1550, BloomeryRules.shaftK(1550, 3), 1e-9);
        assertEquals(1300, BloomeryRules.shaftK(1550, 4), 1e-9);
        assertEquals(1050, BloomeryRules.shaftK(1550, 11), 1e-9);
        assertEquals(550, BloomeryRules.shaftK(1550, 16), 1e-9);
        assertEquals(4 * 5, ShaftFurnace.capacity(5));
    }

    @Test
    void genericFurnaceModelReachesTheTuyereTemperatures() {
        for (int bellows = 0; bellows <= 5; bellows++) {
            FurnaceParams params = ShaftFurnace.params(BASE, bellows);
            assertEquals(BloomeryRules.tuyereK(bellows), params.targetK(FurnaceFuel.CHARCOAL, bellows > 0), 1e-6, bellows + " bellows");
        }
        // Sixty seconds of preheating bring a cold shaft to within 30 K of the charcoal fire.
        Run run = new Run().preheat(4);
        assertTrue(run.model.temperature() > 1270 && run.model.temperature() < 1300, "preheated to " + run.model.temperature());
    }

    @Test
    void burdenDescendsOneLayerEveryTwentySecondsUnderBlastOnly() {
        Run run = new Run().preheat(4).fill(4, 1, 1, BloomeryRules.richHematite(), null);
        assertEquals(16, run.shaft.layerCount(), "four layers to a block");
        assertFalse(run.shaft.charge(CHARCOAL, 4), "a full shaft takes no more");
        for (int i = 0; i < 100; i++) run.shaft.second(run.model, BASE);
        assertEquals(16, run.shaft.layerCount(), "no blast, no descent");
        // The first layer holds what is left of the preheating charcoal as well; blow it down, then count.
        for (int i = 0; run.shaft.descents() == 0; i++) {
            if (i % 5 == 0) run.shaft.pump(0);
            run.shaft.second(run.model, BASE);
        }
        for (int i = 0; i < 60; i++) {
            if (i % 5 == 0) run.shaft.pump(0);
            run.shaft.second(run.model, BASE);
        }
        assertEquals(12, run.shaft.layerCount(), "three layers in sixty seconds of blast");
        assertEquals(4, run.shaft.descents());
        // A layer with two pieces of charcoal takes twice as long to burn away.
        ShaftFurnace rich = new ShaftFurnace();
        assertTrue(rich.charge(CHARCOAL, 4) && rich.charge(CHARCOAL, 4) && rich.charge(BloomeryRules.richHematite(), 4));
        assertEquals(40, rich.descentSeconds());
    }

    @Test
    void chargingBuildsLayersOfCharcoalThenOre() {
        ShaftFurnace shaft = new ShaftFurnace();
        Mixture ore = BloomeryRules.richHematite();
        assertTrue(shaft.charge(CHARCOAL, 3) && shaft.charge(ore, 3));
        assertEquals(1, shaft.layerCount());
        assertTrue(shaft.charge(CHARCOAL, 3), "charcoal on top of ore starts the next layer");
        assertEquals(2, shaft.layerCount());
        assertTrue(shaft.charge(CHARCOAL, 3) && shaft.charge(ore, 3) && shaft.charge(ore, 3));
        assertEquals(2, shaft.layerCount(), "two charcoal and two ore still make one layer");
        assertTrue(shaft.charge(ore, 3));
        assertEquals(3, shaft.layerCount(), "a third piece of ore does not fit");
        assertEquals(4 * BloomeryRules.ORE_IRON_MOL, shaft.ironCharged(), 1e-9);
        assertFalse(shaft.charge(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 5), 3), "sand is not a charge");
    }

    // ---- 炉高与回收率

    @Test
    void recoveryRisesWithShaftHeightAsInTheReferenceTable() {
        double three = standard(3, BloomeryRules.richHematite(), null).recovery();
        double four = standard(4, BloomeryRules.richHematite(), null).recovery();
        double five = standard(5, BloomeryRules.richHematite(), null).recovery();
        // docs/013: 35% / 50% / 60%, rich ore, no flux. Tolerance: 3 percentage points.
        assertEquals(0.35, three, 0.03, "height 3");
        assertEquals(0.50, four, 0.03, "height 4");
        assertEquals(0.60, five, 0.03, "height 5");
        assertTrue(three < four && four < five);
        assertTrue(standard(2, BloomeryRules.richHematite(), null).recovery() < three, "a two-block stump is worse still");
        double six = standard(6, BloomeryRules.richHematite(), null).recovery();
        assertTrue(six > five && six - five < five - four, "more height keeps helping, with diminishing returns");
    }

    @Test
    void standardBloomIsWroughtIronWithAQuarterSlag() {
        ShaftFurnace shaft = standard(4, BloomeryRules.richHematite(), null);
        assertEquals(Outcome.WROUGHT, shaft.outcome());
        assertTrue(shaft.bloomCarbonPercent() < BloomeryRules.WROUGHT_CARBON_PERCENT, "C " + shaft.bloomCarbonPercent());
        assertEquals(Forging.BLOOM_SLAG_PERCENT, shaft.bloomSlagPercent(), 4, "the forge module's standard bloom is 25% slag");
        Mixture bloom = shaft.bloom();
        assertTrue(bloom.contains(IronChemistry.FAYALITE), "the slag in it is fayalite");
        assertFalse(bloom.contains(IronChemistry.CEMENTITE), "carbon is handed to the forge as elemental carbon");
        assertEquals(shaft.bloomIronMol(), IronProperties.ironMol(bloom), 1e-9);
    }

    @Test
    void limeFluxRaisesRecoveryAndUnroastedOreLowersIt() {
        for (int height = 3; height <= 5; height++) {
            double plain = standard(height, BloomeryRules.richHematite(), null).recovery();
            double fluxed = standard(height, BloomeryRules.richHematite(), BloomeryRules.limeFlux()).recovery();
            double raw = standard(height, BloomeryRules.rawHematite(), null).recovery();
            assertTrue(fluxed > plain + 0.02, "lime frees iron from the slag at height " + height + ": " + plain + " -> " + fluxed);
            assertTrue(raw < plain - 0.03, "raw ore loses at height " + height);
            if (height >= 4) {
                // docs/013: unroasted ore costs 15 points. Tolerance: 3 points, for shafts of four blocks and more.
                assertEquals(0.15, plain - raw, 0.03, "height " + height);
            }
        }
        // With lime the slag is calcium silicate instead of fayalite.
        Run run = new Run().preheat(4).fill(4, 1, 1, BloomeryRules.richHematite(), BloomeryRules.limeFlux()).blow(1, false);
        assertTrue(run.shaft.slag().contains(TRTRSubstances.CALCIUM_SILICATE));
        assertFalse(run.shaft.slag().contains(IronChemistry.FAYALITE));
    }

    @Test
    void slagTakesTwoIronForEverySilica() {
        // A layer that reaches the hearth unreduced: everything is FeO, and each SiO2 binds two of them.
        ShaftFurnace shaft = new ShaftFurnace();
        shaft.charge(CHARCOAL, 3);
        shaft.charge(BloomeryRules.poorHematite(), 3);
        shaft.descend(1490); // with this heavy burden: hot enough for fayalite, too cold for direct reduction
        double silica = 3 * BloomeryRules.ORE_SILICA_MOL;
        assertEquals(silica, shaft.slag().amountOf(IronChemistry.FAYALITE) + shaft.rawBloom().amountOf(IronChemistry.FAYALITE), 1e-9);
        assertEquals(0, shaft.bloomIronMol(), 1e-9);
        // Hotter, and the free FeO is partly reduced on the charcoal bed; the bound FeO is not.
        ShaftFurnace hot = new ShaftFurnace();
        hot.charge(CHARCOAL, 3);
        hot.charge(BloomeryRules.poorHematite(), 3);
        hot.descend(1600);
        assertEquals(BloomeryRules.DIRECT_REDUCTION_SHARE * (BloomeryRules.ORE_IRON_MOL - 2 * silica), hot.bloomIronMol(), 1e-9);
    }

    // ---- 炭矿比

    @Test
    void charcoalToOreRatioGivesTheFourOutcomes() {
        Mixture ore = BloomeryRules.richHematite();
        // 1:2 — a cold furnace: the slag never melts and everything freezes into a scaffold.
        Run cold = new Run().preheat(4).fill(4, 1, 2, ore, null).blow(1, true);
        assertEquals(Outcome.COLD, cold.shaft.outcome());
        assertTrue(BloomeryRules.hearthK(BloomeryRules.tuyereK(1), 2) < IronChemistry.FAYALITE_FORMATION.condition().minTempK(),
                "twice the standard burden per charcoal chills the hearth below the slag's melting point");
        assertTrue(cold.shaft.slagLevel() < 0.5, "next to nothing to tap");
        assertTrue(cold.shaft.bloomSlagPercent() > 80);
        // 1:1 — wrought iron, C < 0.1%.
        ShaftFurnace wrought = standard(4, 1, 1, ore, null, 1);
        assertEquals(Outcome.WROUGHT, wrought.outcome());
        assertTrue(wrought.bloomCarbonPercent() < 0.1);
        // 3:2 — a steely bloom, C 0.3–0.8%.
        ShaftFurnace steely = standard(4, 3, 2, ore, null, 1);
        assertEquals(Outcome.STEELY, steely.outcome());
        assertTrue(steely.bloomCarbonPercent() >= 0.3 && steely.bloomCarbonPercent() <= 0.8, "C " + steely.bloomCarbonPercent());
        assertEquals(0, steely.castIronTapped(), 1e-9);
        assertTrue(steely.recovery() > wrought.recovery(), "more fuel also wins more iron");
        // 2:1 at 1550 K — still solid, but very high in carbon.
        ShaftFurnace hard = standard(4, 2, 1, ore, null, 1);
        assertEquals(Outcome.STEELY, hard.outcome());
        assertTrue(hard.bloomCarbonPercent() > steely.bloomCarbonPercent() && hard.castIronTapped() == 0);
        // 2:1 with the tuyere at 1650 K — most of the iron melts and runs out as cast iron, C > 2%.
        Run cast = new Run().preheat(4).fill(4, 2, 1, ore, null).blow(3, true);
        cast.pig = cast.pig.plusAll(cast.shaft.tapMelt());
        assertEquals(Outcome.CAST_IRON, cast.shaft.outcome());
        assertTrue(IronProperties.carbonPercent(cast.pig) > 2, "C " + IronProperties.carbonPercent(cast.pig));
        assertEquals(cast.shaft.castIronTapped(), BloomeryRules.metallicIronMol(cast.pig), 1e-9);
        assertTrue(cast.shaft.castIronTapped() > cast.shaft.bloomIronMol());
        // The same charge with a single bellows stays below the liquidus.
        assertTrue(BloomeryRules.liquidusK(BloomeryRules.SOLID_CARBON_LIMIT) > BloomeryRules.tuyereK(1));
        assertTrue(BloomeryRules.liquidusK(BloomeryRules.SOLID_CARBON_LIMIT) < BloomeryRules.tuyereK(3));
    }

    // ---- 渣

    @Test
    void untappedSlagRisesToTheTuyereAndChokesIt() {
        Run run = new Run().preheat(4).fill(4, 1, 1, BloomeryRules.richHematite(), null).blow(1, false);
        assertTrue(run.shaft.choked(), "slag level " + run.shaft.slagLevel());
        assertTrue(run.shaft.layerCount() > 0, "the burden hangs: " + run.shaft.layerCount() + " layers left");
        assertEquals(0, run.shaft.activeBellows(), "the blast no longer gets in");
        assertTrue(run.model.temperature() < BloomeryRules.SLAG_FREEZE_K, "and the hearth cools until the slag freezes");
        double before = run.shaft.bloomIronMol();
        // Tapped in time, the same charge runs through.
        Run tapped = new Run().preheat(4).fill(4, 1, 1, BloomeryRules.richHematite(), null).blow(1, true);
        assertEquals(0, tapped.shaft.layerCount());
        assertTrue(tapped.shaft.bloomIronMol() > before);
        assertFalse(tapped.shaft.choked());
    }

    @Test
    void ironAndCarbonAreConserved() {
        Run run = new Run().preheat(4).fill(4, 1, 1, BloomeryRules.richHematite(), null);
        double charged = run.shaft.ironCharged();
        double tappedIron = 0;
        while (run.shaft.layerCount() > 0) {
            if (run.seconds % 5 == 0) run.shaft.pump(0);
            run.shaft.second(run.model, BASE);
            if (run.shaft.slagLevel() > 0.7) tappedIron += atomsOf(run.shaft.tapSlag(), Element.FE);
            run.seconds++;
        }
        double left = atomsOf(run.shaft.rawBloom(), Element.FE) + atomsOf(run.shaft.slag(), Element.FE) + tappedIron;
        assertEquals(charged, left, 1e-6, "every mol of iron ends in the bloom or in the slag");
    }

    private static double atomsOf(Mixture mixture, Element element) {
        double total = 0;
        for (var entry : mixture.asMap().entrySet()) {
            total += entry.getKey().formula().atoms().getOrDefault(element, 0) * entry.getValue();
        }
        return total;
    }

    // ---- 铁矿

    @Test
    void chargesAreRecognisedByComposition() {
        assertEquals(Kind.FUEL, BloomeryRules.kindOf(CHARCOAL));
        for (Mixture ore : new Mixture[] {BloomeryRules.richHematite(), BloomeryRules.rawHematite(), BloomeryRules.bogIron(),
                BloomeryRules.magnetiteOre(), BloomeryRules.sideriteOre(), BloomeryRules.poorHematite()}) {
            assertEquals(Kind.ORE, BloomeryRules.kindOf(ore));
        }
        assertEquals(Kind.FLUX, BloomeryRules.kindOf(BloomeryRules.limeFlux()));
        assertEquals(Kind.FLUX, BloomeryRules.kindOf(LimeRules.limestone()));
        assertEquals(Kind.METAL, BloomeryRules.kindOf(BloomeryRules.pigIron()));
        assertNull(BloomeryRules.kindOf(Ores.malachite(Ores.Grade.RICH)), "copper ore with a little iron in it is not iron ore");
        assertNull(BloomeryRules.kindOf(Ores.chalcocite()));
        assertNull(BloomeryRules.kindOf(Mixture.empty(Heat.AMBIENT_K)));
        assertEquals(4.0, IronProperties.carbonPercent(BloomeryRules.pigIron()), 1e-6);
        assertEquals(BloomeryRules.PIG_LUMP_MOL, BloomeryRules.metallicIronMol(BloomeryRules.pigIron()), 1e-9);
    }

    @Test
    void roastingDrivesOffWaterAndCarbonDioxideAndOxidisesToHematite() {
        double kiln = 900; // docs/013: 陶窑 900 K
        Mixture bog = BloomeryRules.roast(BloomeryRules.bogIron(), kiln);
        assertEquals(BloomeryRules.ORE_IRON_MOL / 2, bog.amountOf(TRTRSubstances.HEMATITE), 1e-9, "goethite to hematite");
        assertFalse(bog.contains(IronChemistry.GOETHITE) || bog.contains(TRTRSubstances.WATER));
        assertEquals(2 * BloomeryRules.bogIron().amountOf(IronChemistry.PHOSPHORUS), bog.amountOf(IronChemistry.PHOSPHORUS_PENTOXIDE),
                1e-9, "the phosphorus stays, burnt to its oxide");
        assertFalse(bog.contains(IronChemistry.PHOSPHORUS));
        Mixture siderite = BloomeryRules.roast(BloomeryRules.sideriteOre(), kiln);
        assertEquals(BloomeryRules.ORE_IRON_MOL / 2, siderite.amountOf(TRTRSubstances.HEMATITE), 1e-9, "siderite through wustite to hematite");
        Mixture magnetite = BloomeryRules.roast(BloomeryRules.magnetiteOre(), kiln);
        assertEquals(BloomeryRules.ORE_IRON_MOL / 2, magnetite.amountOf(TRTRSubstances.HEMATITE), 1e-9, "magnetite oxidised");
        Mixture hematite = BloomeryRules.roast(BloomeryRules.rawHematite(), kiln);
        assertTrue(KilnRules.sameComposition(hematite, BloomeryRules.richHematite()), "raw hematite only dries");
        // Below the thresholds nothing happens.
        assertTrue(KilnRules.sameComposition(BloomeryRules.roast(BloomeryRules.bogIron(), 500), BloomeryRules.bogIron()));
        for (Mixture raw : new Mixture[] {BloomeryRules.rawHematite(), BloomeryRules.bogIron(), BloomeryRules.magnetiteOre(),
                BloomeryRules.sideriteOre()}) {
            assertEquals(BloomeryRules.RAW_REDUCIBILITY, BloomeryRules.reducibility(raw), 1e-9);
            assertEquals(1.0, BloomeryRules.reducibility(BloomeryRules.roast(raw, kiln)), 1e-9);
        }
    }

    @Test
    void bogIronMakesPhosphoricIronUnlessLimed() {
        Mixture roasted = BloomeryRules.roast(BloomeryRules.bogIron(), 900);
        Mixture plain = standard(4, roasted, null).bloom();
        double phosphorus = IronProperties.metalAtomPercent(plain, Element.P);
        assertTrue(phosphorus > 0.3, "cold-short: P " + phosphorus + " atom%");
        assertTrue(IronProperties.toughness(null, 0, phosphorus, 0, 0, 0.05, true, false) < 0.7, "brittle in the cold");
        assertEquals(1.0, IronProperties.toughness(null, 0, phosphorus, 0, 0, 0.05, false, false), 1e-9, "fine where it is warm");
        // Lime beyond what the silica takes fixes the phosphorus in the slag.
        Mixture limed = standard(4, roasted, BloomeryRules.limeFlux()).bloom();
        assertTrue(IronProperties.metalAtomPercent(limed, Element.P) < 0.5 * phosphorus);
    }

    // ---- 地质模块的矿石

    private static Mixture portion(Mixture lump) {
        return lump.scaled(1.0 / BloomeryRules.portions(lump));
    }

    @Test
    void geologyOresAreIronOresAndBreakIntoStandardPortions() {
        Mixture rich = OreType.HEMATITE.composition(Ores.Grade.RICH);
        Mixture medium = OreType.HEMATITE.composition(Ores.Grade.MEDIUM);
        for (OreType type : new OreType[] {OreType.HEMATITE, OreType.BOG_IRON, OreType.GOSSAN, OreType.SIDERITE, OreType.MAGNETITE,
                OreType.BANDED_IRON}) {
            Mixture lump = type.composition(Ores.Grade.MEDIUM);
            assertEquals(Kind.ORE, BloomeryRules.kindOf(lump), type.key());
            assertTrue(BloomeryRules.tooBig(lump), type.key() + " comes out of the ground as a lump");
            Mixture piece = portion(lump);
            assertFalse(BloomeryRules.tooBig(piece), type.key());
            assertEquals(BloomeryRules.ORE_IRON_MOL, BloomeryRules.oreIronMol(piece), 0.5 * BloomeryRules.ORE_IRON_MOL, type.key());
        }
        assertEquals(8, BloomeryRules.portions(rich));
        assertEquals(6, BloomeryRules.portions(medium));
        assertFalse(BloomeryRules.tooBig(BloomeryRules.richHematite()), "the reference charge is one portion");
        assertFalse(BloomeryRules.tooBig(CHARCOAL) || BloomeryRules.tooBig(BloomeryRules.pigIron()), "only ore is ever too big");
        for (OreType type : new OreType[] {OreType.MALACHITE, OreType.CHALCOPYRITE, OreType.GALENA, OreType.PYROLUSITE}) {
            assertNull(BloomeryRules.kindOf(type.composition(Ores.Grade.RICH)), type.key() + " is not an iron ore");
        }
    }

    @Test
    void gangueDecidesWhatGeologicalOreYields() {
        // Rich hematite from the ground (62% Fe, 0.16 SiO2 per Fe) against the reference charge (65% Fe, 0.10 SiO2 per Fe).
        Mixture rich = BloomeryRules.roast(portion(OreType.HEMATITE.composition(Ores.Grade.RICH)), 900);
        Mixture medium = BloomeryRules.roast(portion(OreType.HEMATITE.composition(Ores.Grade.MEDIUM)), 900);
        double reference = standard(4, BloomeryRules.richHematite(), null).recovery();
        double fromRich = standard(4, rich, null).recovery();
        double fromMedium = standard(4, medium, null).recovery();
        assertEquals(0.42, fromRich, 0.04, "rich hematite as mined, height 4");
        assertTrue(fromRich < reference - 0.03, "more gangue, less iron: " + fromRich + " vs " + reference);
        assertEquals(0.37, fromMedium, 0.04, "medium hematite as mined, height 4");
        assertTrue(fromMedium < fromRich - 0.02, "medium ore loses more of its iron to the slag: " + fromMedium);
        // Lime on top of this heavy ore chills the hearth (one charcoal has more to heat) and costs more than it frees.
        double limed = standard(4, medium, BloomeryRules.limeFlux()).recovery();
        assertTrue(limed < fromMedium, "limed " + limed);
        System.out.printf("geology hematite, height 4: rich %.3f, medium %.3f, medium limed %.3f, reference %.3f, P %.3f at%%%n",
                fromRich, fromMedium, limed, reference,
                IronProperties.metalAtomPercent(standard(4, rich, null).bloom(), Element.P));
        for (int height = 3; height <= 5; height++) {
            System.out.printf("height %d: reference %.3f, limed %.3f, raw %.3f, geology rich %.3f%n", height,
                    standard(height, BloomeryRules.richHematite(), null).recovery(),
                    standard(height, BloomeryRules.richHematite(), BloomeryRules.limeFlux()).recovery(),
                    standard(height, BloomeryRules.rawHematite(), null).recovery(), standard(height, rich, null).recovery());
        }
        // Roasted hematite makes sound iron: P below the 0.1 atom% at which cold-shortness begins.
        double phosphorus = IronProperties.metalAtomPercent(standard(4, rich, null).bloom(), Element.P);
        assertTrue(phosphorus > 0 && phosphorus < 0.1, "P " + phosphorus + " atom%");
        // Charged unroasted, all of the ore's phosphorus ends up in less iron.
        Mixture raw = portion(OreType.HEMATITE.composition(Ores.Grade.RICH));
        assertTrue(IronProperties.metalAtomPercent(standard(4, raw, null).bloom(), Element.P) > 3 * phosphorus);
    }

    @Test
    void pigIronCanBeRechargedAndIsDecarburisedByAnIronRichSlag() {
        ShaftFurnace shaft = new ShaftFurnace();
        shaft.charge(CHARCOAL, 3);
        shaft.charge(BloomeryRules.richHematite(), 3);
        shaft.charge(BloomeryRules.pigIron().scaled(0.1), 3);
        double carbonBefore = BloomeryRules.pigIron().scaled(0.1).amountOf(IronChemistry.CEMENTITE);
        shaft.descend(1460);
        double carbonAfter = shaft.rawBloom().amountOf(IronChemistry.CEMENTITE) + shaft.melt().amountOf(IronChemistry.CEMENTITE);
        assertTrue(carbonAfter < carbonBefore, "FeO burns carbon out of the iron");
        assertTrue(shaft.bloomIronMol() + shaft.meltIronMol() > 1.0 - 1e-9, "and the metal is kept");
    }

    @Test
    void liningParametersComeFromTheGenericModel() {
        FurnaceParams brick = ShaftFurnace.params(FurnaceParams.builder().lining(1500, com.trtr.multiblock.Cell.Lining.ACIDIC).build(), 1);
        assertEquals(BloomeryRules.LINING_CAPACITY, brick.liningCapacity(), 1e-9);
        FurnaceModel model = new FurnaceModel();
        ShaftFurnace shaft = new ShaftFurnace();
        for (int i = 0; i < 12; i++) {
            shaft.charge(CHARCOAL, 3);
        }
        shaft.beforeStep(model);
        model.ignite();
        int seconds = 0;
        while (!model.liningFailed(brick) && seconds < 5000) {
            shaft.pump(0);
            for (int i = 0; i < 6 && shaft.layerCount() < 12; i++) shaft.charge(CHARCOAL, 3);
            shaft.beforeStep(model);
            model.step(shaft.params(brick), false);
            shaft.afterStep(model);
            seconds++;
        }
        // Red brick is rated 1500 K: at 1550 K it lasts 48000 / 50 = 960 s of blast, about three runs.
        assertTrue(seconds > 900 && seconds < 1100, "red brick lining failed after " + seconds + " s");
    }
}
