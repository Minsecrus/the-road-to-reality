package com.trtr.process;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.MaterialCompatibility.Rating;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** docs/014 M4d、docs/016、docs/017 里合成模块用到的参考值。 */
class SynthesisRulesTest {
    @BeforeAll
    static void load() {
        SynthesisSubstances.all();
        SynthesisReactions.installAqueous();
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((com.trtr.chem.Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    @Test
    void everyReactionIsBalanced() {
        for (Reaction reaction : SynthesisReactions.all()) {
            java.util.Map<com.trtr.chem.Element, Double> net = new java.util.HashMap<>();
            reaction.reactants().forEach((s, n) -> s.formula().atoms().forEach((e, c) -> net.merge(e, (double) c * n, Double::sum)));
            reaction.products().forEach((s, n) -> s.formula().atoms().forEach((e, c) -> net.merge(e, -(double) c * n, Double::sum)));
            net.forEach((element, count) -> assertEquals(0, count, 1e-9, reaction.id() + " " + element));
        }
    }

    @Test
    void producerAlternatesBlowAndSteam() {
        // cold bed: air passes unburnt
        SynGas.Producer cold = SynGas.blow(100, 0, 0, 293);
        assertEquals(100, cold.carbonMol(), 1e-9);
        assertEquals(2.1, cold.gas().amountOf(OXYGEN), 1e-9);
        // lit below 1200 K: CO2, strongly exothermic
        SynGas.Producer low = SynGas.blow(100, 0, 0, 800);
        assertEquals(2.1, low.gas().amountOf(CARBON_DIOXIDE), 1e-9);
        assertTrue(low.temperatureK() > 810);
        // above 1200 K: producer gas, CO and nitrogen, no free oxygen
        SynGas.Producer hot = SynGas.blow(100, 0, 0, 1300);
        assertEquals(4.2, hot.gas().amountOf(CARBON_MONOXIDE), 1e-9);
        assertEquals(7.9, hot.gas().amountOf(NITROGEN), 1e-9);
        assertEquals(0, hot.gas().amountOf(OXYGEN), 1e-9);
        assertEquals(95.8, hot.carbonMol(), 1e-9);
        // steam: equal CO and H2, the bed cools; below 1100 K nothing
        SynGas.Producer run = SynGas.steam(100, 0, 50, 1300);
        assertEquals(2, run.gas().amountOf(HYDROGEN), 1e-9);
        assertEquals(2, run.gas().amountOf(CARBON_MONOXIDE), 1e-9);
        assertEquals(48, run.waterMol(), 1e-9);
        assertTrue(run.temperatureK() < 1300 - 4);
        assertTrue(SynGas.steam(100, 0, 50, 1099).gas().isEmpty());
        // a blow from 1100 K reaches 1500 K in about a minute; the run back down gives well over 100 mol H2
        double t = 1100;
        int seconds = 0;
        while (t < 1500 && seconds < 600) {
            t = SynGas.blow(1000, 0, 0, t).temperatureK();
            seconds++;
        }
        assertTrue(seconds > 30 && seconds < 120, "blow seconds " + seconds);
        double hydrogen = 0;
        while (t >= 1100) {
            SynGas.Producer step = SynGas.steam(1000, 0, 1000, t);
            hydrogen += step.gas().amountOf(HYDROGEN);
            t = step.temperatureK();
        }
        assertTrue(hydrogen > 100, "hydrogen per run " + hydrogen);
        // sulfur in the coke comes out as SO2 on the blow
        assertTrue(SynGas.blow(100, 1, 0, 1300).gas().amountOf(SULFUR_DIOXIDE) > 0);
    }

    @Test
    void shiftNeedsItsWindowItsCatalystAndWater() {
        Mixture gas = mix(CARBON_MONOXIDE, 2, HYDROGEN, 2, NITROGEN, 1);
        SynGas.Shift ok = SynGas.shift(gas, 10, 700, 1.0);
        assertEquals(2, ok.converted(), 1e-9);
        assertEquals(4, ok.gas().amountOf(HYDROGEN), 1e-9);
        assertEquals(2, ok.gas().amountOf(CARBON_DIOXIDE), 1e-9);
        assertEquals(8, ok.waterMol(), 1e-9);
        assertEquals(0, SynGas.shift(gas, 10, 599, 1.0).converted(), 1e-9);
        assertEquals(0, SynGas.shift(gas, 10, 751, 1.0).converted(), 1e-9);
        assertEquals(0, SynGas.shift(gas, 10, 700, 0).converted(), 1e-9);
        assertEquals(0, SynGas.shift(gas, 0, 700, 1.0).converted(), 1e-9);
        assertEquals(1.0, SynGas.shift(gas, 10, 700, 0.2).converted(), 1e-9);
        assertTrue(Math.abs(ok.heatKJ()) < 10, "vaporising the water cancels the heat of the shift");
        // sulfur poisons slowly: 1% per mol
        assertEquals(0.98, SynGas.shift(gas.plus(SULFUR_DIOXIDE, 2), 10, 700, 1.0).activity(), 1e-9);
        // a campfire under the reactor holds it inside the window; a furnace is too hot
        double campfire = 293;
        double furnace = 293;
        for (int i = 0; i < 2000; i++) {
            campfire = SynGas.reactorStep(campfire, 900, 0);
            furnace = SynGas.reactorStep(furnace, 1100, 0);
        }
        assertTrue(SynGas.shiftWindow(campfire), "campfire " + campfire);
        assertFalse(SynGas.shiftWindow(furnace), "furnace " + furnace);
    }

    @Test
    void lyeScrubsCarbonDioxideAndWaterHardlyDoes() {
        Mixture gas = mix(CARBON_DIOXIDE, 2, HYDROGEN, 6, NITROGEN, 2);
        Scrubbing.Pass lye = Scrubbing.pass(gas, Solution.of(4000, SODIUM_HYDROXIDE, 20), Scrubbing.registry());
        assertEquals(0.2, lye.exhaust().amountOf(CARBON_DIOXIDE), 1e-6);
        assertEquals(1.8, lye.liquid().solutes().amountOf(SODIUM_CARBONATE), 1e-6);
        assertEquals(16.4, lye.liquid().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6);
        assertEquals(6, lye.exhaust().amountOf(HYDROGEN), 1e-9);
        Scrubbing.Pass water = Scrubbing.pass(gas, Solution.water(4000), Scrubbing.registry());
        assertEquals(2 - 4 * Scrubbing.CO2_MOL_PER_LITRE, water.exhaust().amountOf(CARBON_DIOXIDE), 1e-6);
        // saturated water takes no more
        assertEquals(2, Scrubbing.pass(gas, water.liquid(), Scrubbing.registry()).exhaust().amountOf(CARBON_DIOXIDE), 1e-6);
        // spent lye lets the gas through; lime brings the lye back (causticizing, 016)
        Scrubbing.Pass spent = Scrubbing.pass(gas, Solution.of(4000, SODIUM_CARBONATE, 5), Scrubbing.registry());
        assertTrue(spent.exhaust().amountOf(CARBON_DIOXIDE) > 1.8);
        Solutions.Reacted regenerated = Solutions.react(lye.liquid(), mix(CALCIUM_HYDROXIDE, 1.8), FluidReactions.AQUEOUS);
        assertEquals(20, regenerated.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6);
    }

    @Test
    void ammoniaLoopReferenceValues() {
        assertEquals(0.75, AmmoniaLoop.compressorMol(1.0), 1e-9);
        assertEquals(0, AmmoniaLoop.compressorMol(0), 1e-9);
        Mixture feed = mix(NITROGEN, 25, HYDROGEN, 75);
        // 100 mol at 700 K in 0.05 blocks: 100 / 2 × 700 / 293 atm
        assertEquals(119.45, AmmoniaLoop.pressureAtm(feed, 700), 0.01);
        assertFalse(AmmoniaLoop.inWindow(700, 119));
        Mixture full = feed.scaled(1.5);
        assertTrue(AmmoniaLoop.inWindow(700, AmmoniaLoop.pressureAtm(full, 700)));
        AmmoniaLoop.Pass pass = AmmoniaLoop.pass(full, 700, 1.0);
        double total = pass.gas().totalMoles();
        assertEquals(0.15, pass.gas().amountOf(AMMONIA) / total, 1e-9);
        // without a condenser nothing more happens; with the ammonia taken out the loop goes on
        assertEquals(0, AmmoniaLoop.pass(pass.gas(), 700, 1.0).ammoniaMade(), 1e-9);
        Mixture stripped = pass.gas().plus(AMMONIA, -AmmoniaLoop.condensable(pass.gas()));
        assertTrue(AmmoniaLoop.pressureAtm(stripped, 700) < 200);
        // too cold, too hot, no catalyst
        assertEquals(0, AmmoniaLoop.pass(full, 640, 1.0).ammoniaMade(), 1e-9);
        assertEquals(0, AmmoniaLoop.pass(full, 810, 1.0).ammoniaMade(), 1e-9);
        assertEquals(0, AmmoniaLoop.pass(full, 700, 0).ammoniaMade(), 1e-9);
        // sulfur: 10% per mol, for good; CO: dead at 2%, back when purged
        assertEquals(0.8, AmmoniaLoop.poisoned(1.0, 2), 1e-9);
        assertEquals(0, AmmoniaLoop.effectiveActivity(1.0, full.plus(CARBON_MONOXIDE, 4)), 1e-9);
        assertEquals(1.0, AmmoniaLoop.effectiveActivity(1.0, full), 1e-9);
        assertTrue(AmmoniaLoop.pass(full.plus(CARBON_MONOXIDE, 1), 700, 1.0).ammoniaMade() < pass.ammoniaMade());
        // hydrogen attack: only the plain carbon steel shell, only hot and at pressure
        assertTrue(AmmoniaLoop.attacked(AmmoniaLoop.Shell.CARBON_STEEL, full, 700));
        assertFalse(AmmoniaLoop.attacked(AmmoniaLoop.Shell.LINED, full, 700));
        assertFalse(AmmoniaLoop.attacked(AmmoniaLoop.Shell.CHROME_STEEL, full, 700));
        assertFalse(AmmoniaLoop.attacked(AmmoniaLoop.Shell.CARBON_STEEL, full, 400));
        assertFalse(AmmoniaLoop.attacked(AmmoniaLoop.Shell.CARBON_STEEL, feed.scaled(0.5), 700));
        assertTrue(AmmoniaLoop.bursts(1200));
        assertFalse(AmmoniaLoop.bursts(1199));
        assertTrue(AmmoniaLoop.feedInSpec(feed));
        assertFalse(AmmoniaLoop.feedInSpec(feed.plus(CARBON_MONOXIDE, 1)));
        assertFalse(AmmoniaLoop.feedInSpec(mix(NITROGEN, 50, HYDROGEN, 50)));
    }

    @Test
    void ammoniaBurnsToNitricAcid() {
        NitricPlant.Burn burn = NitricPlant.burn(mix(AMMONIA, 1), 1.0);
        assertEquals(1, burn.burned(), 1e-9);
        assertEquals(1, burn.out().amountOf(NITROGEN_DIOXIDE), 1e-9);
        assertEquals(1.75, burn.out().amountOf(OXYGEN), 1e-9);
        assertEquals(0, burn.out().amountOf(AMMONIA), 1e-9);
        // a worn gauze lets ammonia slip; more than 1 mol a second is not drawn
        assertEquals(0.5, NitricPlant.burn(mix(AMMONIA, 1), 0.5).out().amountOf(AMMONIA), 1e-9);
        assertEquals(1, NitricPlant.burn(mix(AMMONIA, 3), 1.0).burned(), 1e-9);
        // 0.1% of the gauze per hour
        double gauze = 1.0;
        for (int i = 0; i < 3600; i++) {
            gauze = NitricPlant.burn(mix(AMMONIA, 1), gauze).gauze();
        }
        assertEquals(0.999, gauze, 1e-6);
        assertEquals(0, NitricPlant.burn(mix(AMMONIA, 1), 0).burned(), 1e-9);
        // absorption: with spare oxygen nearly all the NO2 ends up as acid
        Scrubbing.Pass absorbed = Scrubbing.pass(burn.out(), Solution.water(1000), Scrubbing.registry());
        assertTrue(absorbed.liquid().solutes().amountOf(NITRIC_ACID) > 0.85, "acid " + absorbed.liquid().solutes().amountOf(NITRIC_ACID));
        double nitrogenOut = absorbed.liquid().solutes().amountOf(NITRIC_ACID) + absorbed.exhaust().amountOf(NITROGEN_DIOXIDE)
                + absorbed.exhaust().amountOf(NITRIC_OXIDE);
        assertEquals(1, nitrogenOut, 1e-6);
        // ammonia into nitric acid gives ammonium nitrate; into sulfuric acid, ammonium sulfate
        Scrubbing.Pass nitrate = Scrubbing.pass(mix(AMMONIA, 0.5), absorbed.liquid(), Scrubbing.registry());
        assertEquals(0.45, nitrate.liquid().solutes().amountOf(AMMONIUM_NITRATE), 1e-6);
        Scrubbing.Pass sulfate = Scrubbing.pass(mix(AMMONIA, 2), Solution.of(1000, SULFURIC_ACID, 2), Scrubbing.registry());
        assertEquals(0.9, sulfate.liquid().solutes().amountOf(AMMONIUM_SULFATE), 1e-6);
    }

    @Test
    void bayerProcessLeavesRedMudAndGivesTheLyeBack() {
        Mixture bauxite = OreType.BAUXITE.composition(Ores.Grade.MEDIUM);
        double gibbsite = bauxite.amountOf(GIBBSITE);
        assertTrue(gibbsite > 0);
        Solution lye = Solution.of(4000, SODIUM_HYDROXIDE, gibbsite * 1.5);
        // not hot enough: nothing
        assertFalse(Bayer.digest(lye.atTemperature(373), bauxite).occurred());
        Bayer.Digestion digestion = Bayer.digest(lye.atTemperature(425), bauxite);
        assertTrue(digestion.occurred());
        assertEquals(gibbsite, digestion.liquor().solutes().amountOf(SODIUM_ALUMINATE), 1e-6);
        assertEquals(gibbsite * 0.5, digestion.liquor().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6);
        Mixture mud = Bayer.redMud(digestion.liquor());
        assertEquals(bauxite.amountOf(HEMATITE), mud.amountOf(HEMATITE), 1e-6);
        assertFalse(mud.contains(GIBBSITE));
        assertTrue(digestion.solids().isEmpty());
        // filtered, cooled and seeded: aluminium hydroxide comes down, all the caustic is back in the liquor
        Solution filtered = digestion.liquor().withSuspended(Mixture.empty(293)).atTemperature(320);
        assertFalse(Solutions.react(filtered, Mixture.empty(293), FluidReactions.AQUEOUS).occurred(), "no seed, no precipitate");
        assertFalse(Solutions.react(filtered.atTemperature(360), mix(GIBBSITE, 0.1), FluidReactions.AQUEOUS).occurred(), "too warm");
        Solutions.Reacted seeded = Solutions.react(filtered, mix(GIBBSITE, 0.1), FluidReactions.AQUEOUS);
        assertEquals(gibbsite * 1.5, seeded.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6);
        double hydroxide = seeded.solution().suspended().amountOf(GIBBSITE) + seeded.sediment().amountOf(GIBBSITE);
        assertEquals(gibbsite + 0.1, hydroxide, 1e-6);
        // rotary kiln: 1300 K, 2 Al(OH)3 → Al2O3
        assertTrue(Bayer.calcine(mix(GIBBSITE, 4), 1299, 1).product().isEmpty());
        Bayer.Calcination burned = Bayer.calcine(mix(GIBBSITE, 4), 1300, 1);
        assertEquals(0.5, burned.product().amountOf(ALUMINA), 1e-9);
        assertEquals(3, burned.charge().amountOf(GIBBSITE), 1e-9);
        double kiln = 293;
        for (int i = 0; i < 3600; i++) kiln = Bayer.kilnStep(kiln, 1, true);
        assertTrue(kiln > 1300 && kiln < 1800, "kiln " + kiln);
        assertEquals(293, Bayer.kilnStep(293, 0, true), 1e-9);
    }

    @Test
    void hydrofluoricAcidEatsGlassAndMakesCryolite() {
        Mixture hot = mix(FLUORITE, 1, SULFURIC_ACID, 1).atTemperature(460);
        Mixture made = SynthesisReactions.FLUORITE_RETORT.settle(hot);
        assertEquals(2, made.amountOf(HYDROFLUORIC_ACID), 1e-9);
        assertEquals(1, made.amountOf(ANHYDRITE), 1e-9);
        assertEquals(1, SynthesisReactions.FLUORITE_RETORT.settle(hot.atTemperature(440)).amountOf(FLUORITE), 1e-9);
        Solution acid = Solution.of(1000, HYDROFLUORIC_ACID, 6);
        assertTrue(MaterialCompatibility.classify(acid).contains(MaterialCompatibility.Content.HYDROFLUORIC));
        assertEquals(Rating.FAIL, MaterialCompatibility.rating(Material.GLASS, acid));
        assertEquals(Rating.FAIL, MaterialCompatibility.rating(Material.GLAZED, acid));
        assertEquals(Rating.OK, MaterialCompatibility.rating(Material.LEAD, acid));
        assertEquals(Corrosion.FAIL_LOSS, Corrosion.minute(Material.GLASS, acid).integrityLoss());
        // HF + aluminium hydroxide + caustic soda → cryolite, which is insoluble
        Solution mixed = Solutions.mix(acid, Solution.of(500, SODIUM_HYDROXIDE, 3), FluidReactions.AQUEOUS).solution();
        Solutions.Reacted reacted = Solutions.react(mixed, mix(GIBBSITE, 1), FluidReactions.AQUEOUS);
        assertEquals(1, reacted.solution().suspended().amountOf(CRYOLITE), 1e-6);
        assertEquals(0, reacted.solution().solutes().amountOf(HYDROFLUORIC_ACID), 1e-6);
    }

    @Test
    void thermiteGivesCarbonFreeMetal() {
        Thermite.Fired iron = Thermite.fire(mix(HEMATITE, 1, ALUMINUM, 2));
        assertEquals(2, iron.metal().amountOf(IRON), 1e-9);
        assertEquals(1, iron.slag().amountOf(ALUMINA), 1e-9);
        assertEquals(0, IronProperties.carbonPercent(iron.metal()), 1e-9);
        assertEquals(2, Thermite.fire(mix(CHROMIA, 1, ALUMINUM, 2)).metal().amountOf(CHROMIUM), 1e-9);
        assertEquals(3, Thermite.fire(mix(PYROLUSITE, 3, ALUMINUM, 4)).metal().amountOf(MANGANESE), 1e-9);
        Thermite.Fired ferrochrome = Thermite.fire(mix(CHROMITE, 3, ALUMINUM, 8, SILICA, 2));
        assertEquals(6, ferrochrome.metal().amountOf(CHROMIUM), 1e-9);
        assertEquals(3, ferrochrome.metal().amountOf(IRON), 1e-9);
        assertEquals(2, ferrochrome.slag().amountOf(SILICA), 1e-9);
        assertTrue(Thermite.ignitable(mix(HEMATITE, 1, ALUMINUM, 2)));
        assertFalse(Thermite.ignitable(mix(HEMATITE, 1)));
        assertFalse(Thermite.ignitable(mix(ALUMINUM, 2, SILICA, 1)));
        assertTrue(Thermite.ignites(mix(MAGNESIUM, 0.1)));
        // tungsten: WO3 + 3H2 above 1100 K; wolframite gives ferrotungsten
        Mixture tungsten = SynthesisReactions.HYDROGEN_REDUCTION.settle(mix(TUNGSTEN_TRIOXIDE, 1, HYDROGEN, 3).atTemperature(1100));
        assertEquals(1, tungsten.amountOf(TUNGSTEN), 1e-9);
        assertEquals(1, SynthesisReactions.HYDROGEN_REDUCTION.settle(mix(TUNGSTEN_TRIOXIDE, 1, HYDROGEN, 3).atTemperature(1000))
                .amountOf(TUNGSTEN_TRIOXIDE), 1e-9);
    }

    private static Mixture steel(double carbonPercent, Object... alloy) {
        Mixture base = IronProperties.withCarbonPercent(Mixture.of(Heat.AMBIENT_K, IRON, 100), carbonPercent);
        return base.plusAll(mix(alloy));
    }

    /** x atom% of an element in 100 mol of iron (carbon ignored: tests below use carbon-free steel for exact numbers). */
    private static double molFor(double percent) {
        return 100 * percent / (100 - percent);
    }

    @Test
    void alloyTermsFollowTheMaterialsTable() {
        Mixture plain = steel(0);
        assertEquals(4.5, AlloySteel.hardness(plain, IronProperties.Treatment.NONE, 0), 1e-9);
        assertFalse(AlloySteel.isAlloySteel(plain));
        assertEquals(4.8, AlloySteel.hardness(steel(0, CHROMIUM, molFor(1)), IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(4.8, AlloySteel.hardness(steel(0, CHROMIUM, molFor(13)), IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(4.7, AlloySteel.hardness(steel(0, MANGANESE, molFor(1)), IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(4.6, AlloySteel.hardness(steel(0, NICKEL, molFor(3)), IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(5.5, AlloySteel.hardness(steel(0, TUNGSTEN, molFor(18)), IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(4.9, AlloySteel.hardness(steel(0, VANADIUM, molFor(1)), IronProperties.Treatment.NONE, 0), 1e-6);
        // high manganese: +2.0 under impact only
        Mixture hadfield = steel(0, MANGANESE, molFor(13));
        assertEquals(4.7, AlloySteel.hardness(hadfield, IronProperties.Treatment.NONE, 0), 1e-6);
        assertEquals(6.7, AlloySteel.impactHardness(hadfield, IronProperties.Treatment.NONE, 0), 1e-6);
        // nickel: toughness +0.2
        assertEquals(0.2, AlloySteel.toughnessBonus(steel(0, NICKEL, molFor(3))), 1e-6);
        // chromium: oil quench hardens like water and does not crack; 13% is stainless
        Mixture chrome = steel(0.8, CHROMIUM, 1.2);
        IronProperties.Treatment oil = new IronProperties.Treatment(IronProperties.Quench.OIL, 0);
        IronProperties.Treatment water = new IronProperties.Treatment(IronProperties.Quench.WATER, 0);
        assertTrue(AlloySteel.oilHardening(chrome));
        assertEquals(AlloySteel.hardness(chrome, water, 0), AlloySteel.hardness(chrome, oil, 0), 1e-9);
        assertEquals(0, AlloySteel.crackChance(steel(1.0, CHROMIUM, 1.2), IronProperties.Quench.OIL), 1e-9);
        assertEquals(Material.IRON, AlloySteel.corrosionClass(steel(0, CHROMIUM, molFor(12))));
        assertEquals(Material.STAINLESS, AlloySteel.corrosionClass(steel(0, CHROMIUM, molFor(13))));
        assertEquals(Rating.OK, MaterialCompatibility.rating(AlloySteel.corrosionClass(steel(0, CHROMIUM, molFor(18), NICKEL, 10)),
                Solution.of(1000, NITRIC_ACID, 1)));
        assertTrue(AlloySteel.resistsHydrogen(chrome));
        assertFalse(AlloySteel.resistsHydrogen(plain));
        // high-speed steel: lathes cut three times as fast
        assertEquals(3, AlloySteel.cuttingSpeedFactor(steel(0, TUNGSTEN, molFor(18))), 1e-9);
        assertEquals(1, AlloySteel.cuttingSpeedFactor(steel(0, TUNGSTEN, molFor(10))), 1e-9);
        // silicon steel halves the core loss
        assertEquals(0.5, AlloySteel.coreLossFactor(steel(0, SILICON, molFor(3))), 1e-6);
        assertEquals(1200, AlloySteel.durability(1.0, 1.0));
        assertEquals(8.0, AlloySteel.miningSpeed(7.5), 1e-9);
        assertEquals(1811, AlloySteel.liquidusK(plain), 1e-9);
    }

    @Test
    void ladleChillsAndFreezes() {
        Mixture melt = steel(0.5);
        assertTrue(Thermite.molten(melt, 1900));
        assertFalse(Thermite.molten(melt, 1700));
        double after = Thermite.chilled(melt, 1900, mix(CHROMIUM, 1));
        assertTrue(after < 1900 && after > 1880, "chilled " + after);
        assertEquals(2300, Thermite.merged(mix(IRON, 10), 1900, mix(IRON, 10), 2700), 1e-9);
    }
}
