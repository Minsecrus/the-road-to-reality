package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.Result;
import com.trtr.process.BlastFurnaceRules.State;
import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.BoilerTier;
import com.trtr.process.SteamRules.Engine;
import org.junit.jupiter.api.Test;

/** M4a 的参考值表（docs/014 铁水与蒸汽）：焦炭、鼓风炉、铸铁、炼钢、轧制、蒸汽、机床。 */
class IronworksRulesTest {
    // ---- coke

    @Test
    void cokeYieldsFollowTheTable() {
        assertEquals(3, Coking.batch(5, Coking.Method.HEAP).coke());
        assertEquals(7, Coking.batch(10, Coking.Method.BEEHIVE).coke());
        Coking.Batch byproduct = Coking.batch(10, Coking.Method.BYPRODUCT);
        assertEquals(7, byproduct.coke());
        assertEquals(30, byproduct.gas().totalMoles(), 1e-9);
        assertEquals(2.0, byproduct.ammoniaMol(), 1e-9);
        double tarMb = byproduct.tarMol() * IronworksChemistry.COAL_TAR.molarMass() / IronworksChemistry.COAL_TAR.density();
        assertEquals(200, tarMb, 1e-6);
        assertTrue(Coking.batch(10, Coking.Method.BEEHIVE).gas().isEmpty(), "the beehive oven burns its by-products");
        assertEquals(0, Coking.batch(1, Coking.Method.HEAP).coke(), "less than one piece is breeze");
    }

    @Test
    void cokeKeepsFixedCarbonAshAndPartOfTheSulfur() {
        for (Coking.Method method : Coking.Method.values()) {
            assertTrue(Coking.carbonConserved(10, method));
        }
        Mixture coal = Coking.coal();
        Mixture coke = Coking.coke();
        assertEquals(10, coke.amountOf(TRTRSubstances.CARBON), 1e-9);
        // 0.7 pieces of coke hold the ash of one coal and 60% of its sulfur
        assertEquals(coal.amountOf(TRTRSubstances.SILICA), 0.7 * coke.amountOf(TRTRSubstances.SILICA), 1e-9);
        assertEquals(0.6 * Coking.sulfurMol(coal), 0.7 * coke.amountOf(TRTRSubstances.TROILITE), 1e-9);
        Coking.Batch batch = Coking.batch(10, Coking.Method.BEEHIVE);
        assertEquals(10 * Coking.sulfurMol(coal), 7 * coke.amountOf(TRTRSubstances.TROILITE) + batch.sulfurToAirMol(), 1e-9);
        assertEquals(3.9e6, IronworksFuels.joules(IronworksFuels.COKE));
        assertEquals(3.3e6, IronworksFuels.joules(IronworksFuels.COAL));
    }

    // ---- blast furnace

    private static Burden standard(double cokeRate, double blastK, double basicity) {
        return BlastFurnaceRules.burden(BlastFurnaceRules.standardOre(), Coking.coke(), cokeRate, blastK, basicity);
    }

    @Test
    void coldAndHotBlastTable() {
        Result cold = BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 1);
        Result hot = BlastFurnaceRules.solve(standard(1.1, 700, 1.15), 700, 7, 1);
        assertEquals(State.RUNNING, cold.state());
        assertEquals(State.RUNNING, hot.state());
        assertEquals(2.0, cold.cokeRate(), 0.06);
        assertEquals(1.1, hot.cokeRate(), 0.04);
        assertEquals(40, cold.ingotsPerDay(), 1.5);
        assertEquals(70, hot.ingotsPerDay(), 2.5);
        assertEquals(0.92, cold.recovery(), 1e-9);
        assertEquals(0.95, hot.recovery(), 1e-9);
        assertEquals(2000, BlastFurnaceRules.blowerWatts(false));
        assertEquals(3000, BlastFurnaceRules.blowerWatts(true));
        // hot blast: the same furnace on little more than half the coke
        assertTrue(hot.cokeRate() < 0.6 * cold.cokeRate());
        // the useful heat per mol of carbon at the tuyeres about doubles
        assertEquals(27.4, BlastFurnaceRules.usefulHeat(293), 0.1);
        assertEquals(56.4, BlastFurnaceRules.usefulHeat(700), 0.1);
    }

    @Test
    void cokeRatesOfTheTableAreNearTheMinimum() {
        // 10% less coke than the table and the hearth runs cold, with cold or hot blast alike
        assertEquals(State.COLD, BlastFurnaceRules.solve(standard(1.8, 293, 1.15), 293, 7, 1).state());
        assertEquals(State.COLD, BlastFurnaceRules.solve(standard(0.95, 700, 1.15), 700, 7, 1).state());
        // hot-blast coke rate with cold blast: cold
        assertEquals(State.COLD, BlastFurnaceRules.solve(standard(1.1, 293, 1.15), 293, 7, 1).state());
    }

    @Test
    void pigIronCompositionComesFromOreCokeAndFlux() {
        Result cold = BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 1);
        Result hot = BlastFurnaceRules.solve(standard(1.1, 700, 1.15), 700, 7, 1);
        Mixture pig = cold.hotMetal();
        double carbon = IronProperties.carbonPercent(pig);
        assertTrue(carbon >= 3.5 && carbon <= 4.5, "C " + carbon);
        double silicon = CastIron.siliconPercent(pig);
        assertTrue(silicon >= 0.5 && silicon <= 3.0, "Si " + silicon);
        assertEquals(cold.siliconPercent(), silicon, 0.05);
        // more coke, hotter hearth, more silicon
        Result rich = BlastFurnaceRules.solve(standard(2.3, 293, 1.15), 293, 7, 1);
        assertTrue(rich.siliconPercent() > cold.siliconPercent() + 0.5);
        assertTrue(rich.ingotsPerDay() < cold.ingotsPerDay(), "extra coke slows the furnace");
        // all the phosphorus of the ore goes into the iron
        Burden burden = standard(2.0, 293, 1.15);
        double phosphorusIn = BlastFurnaceRules.phosphorusMol(burden.all()) * cold.fraction();
        assertEquals(phosphorusIn, 4 * pig.amountOf(IronworksChemistry.PHOSPHORUS), 1e-9);
        // sulfur comes with the coke; less coke with hot blast, less sulfur
        double coldSulfur = CastIron.atomPercent(pig, Element.S);
        double hotSulfur = CastIron.atomPercent(hot.hotMetal(), Element.S);
        assertTrue(coldSulfur > hotSulfur && hotSulfur > 0);
        // manganese from pyrolusite in the burden
        Burden manganese = new Burden(burden.ore().plus(IronworksChemistry.PYROLUSITE, 1), burden.coke().scaled(1.1), burden.flux());
        assertTrue(BlastFurnaceRules.solve(manganese, 293, 7, 1).hotMetal().amountOf(IronworksChemistry.MANGANESE) > 0);
        assertEquals(0, pig.amountOf(IronworksChemistry.MANGANESE));
    }

    @Test
    void basicityWindowFailsOnBothSides() {
        Result good = BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 1);
        assertEquals(1.15, good.basicity(), 0.01);
        // too acid: sticky slag carries iron away and holds no sulfur
        Result acid = BlastFurnaceRules.solve(standard(2.3, 293, 0.6), 293, 7, 1);
        assertTrue(acid.recovery() < good.recovery() - 0.1);
        assertTrue(CastIron.atomPercent(acid.hotMetal(), Element.S) > 3 * CastIron.atomPercent(good.hotMetal(), Element.S));
        // too basic: the slag will not melt and the hearth freezes
        Result basic = BlastFurnaceRules.solve(standard(2.0, 293, 1.5), 293, 7, 1);
        assertEquals(State.FROZEN, basic.state());
        assertEquals(0, basic.fraction());
        assertEquals(State.RUNNING, BlastFurnaceRules.solve(standard(2.0, 293, 1.0), 293, 7, 1).state());
        assertEquals(State.RUNNING, BlastFurnaceRules.solve(standard(2.05, 293, 1.3), 293, 7, 1).state());
        assertTrue(BlastFurnaceRules.sulfurToIron(1.3) < BlastFurnaceRules.sulfurToIron(1.0));
    }

    @Test
    void shaftIsSolvedLayerByLayer() {
        // hematite carries 1.5 O per Fe; what the gas has not taken by the bosh is reduced directly by carbon
        assertEquals(0.533, BlastFurnaceRules.oxygenAtBosh(1.5, 7), 1e-3);
        assertEquals(0.0, BlastFurnaceRules.oxygenAtBosh(1.5, 11), 1e-9);
        double previous = Double.MAX_VALUE;
        for (int height = 7; height <= 11; height++) {
            double left = BlastFurnaceRules.oxygenAtBosh(1.5, height);
            assertTrue(left <= previous + 1e-9, "a taller shaft reduces more");
            previous = left;
        }
        // a taller furnace needs less coke for the same burden and makes more iron
        Burden burden = standard(2.0, 293, 1.15);
        Result low = BlastFurnaceRules.solve(burden, 293, 7, 1);
        Result tall = BlastFurnaceRules.solve(burden, 293, 11, 1);
        assertTrue(tall.siliconPercent() > low.siliconPercent(), "the spare heat goes into silicon");
        assertEquals(State.RUNNING, BlastFurnaceRules.solve(standard(1.8, 293, 1.15), 293, 11, 1).state());
        // top gas of a hot-blast furnace: about a quarter CO
        Mixture gas = BlastFurnaceRules.solve(standard(1.1, 700, 1.15), 700, 7, 1).topGas();
        assertEquals(0.25, gas.amountOf(TRTRSubstances.CARBON_MONOXIDE) / gas.totalMoles(), 0.04);
    }

    @Test
    void ironIsConservedBetweenMetalAndSlag() {
        Burden burden = standard(2.0, 293, 1.15);
        Result result = BlastFurnaceRules.solve(burden, 293, 7, 1);
        double in = BlastFurnaceRules.ironMol(burden.all()) * result.fraction();
        double out = result.hotMetal().amountOf(TRTRSubstances.IRON) + result.hotMetal().amountOf(TRTRSubstances.TROILITE)
                + result.slag().amountOf(IronworksChemistry.WUSTITE);
        assertEquals(in, out, 1e-9);
        // half blast, half output
        Result half = BlastFurnaceRules.solve(burden, 293, 7, 0.5);
        assertEquals(result.fraction() / 2, half.fraction(), result.fraction() * 0.05);
        assertEquals(State.IDLE, BlastFurnaceRules.solve(burden, 293, 7, 0).state());
    }

    @Test
    void pairedStovesKeepTheBlastAt700K() {
        double[] stoves = {Heat.AMBIENT_K, Heat.AMBIENT_K};
        int onBlast = 0;
        double lowest = Double.MAX_VALUE;
        for (int second = 0; second < 3000; second++) {
            onBlast = BlastFurnaceRules.stoveOnBlast(stoves[0], stoves[1], onBlast);
            stoves[onBlast] = BlastFurnaceRules.stoveBlown(stoves[onBlast], 1);
            stoves[1 - onBlast] = BlastFurnaceRules.stoveHeated(stoves[1 - onBlast], 1);
            if (second > 600) {
                lowest = Math.min(lowest, BlastFurnaceRules.stoveBlastK(stoves[onBlast]));
            }
        }
        assertEquals(700, lowest, 5, "once warmed up the pair never lets the blast fall below 700 K");
        // without gas they run down to cold blast
        for (int second = 0; second < 3000; second++) {
            onBlast = BlastFurnaceRules.stoveOnBlast(stoves[0], stoves[1], onBlast);
            stoves[onBlast] = BlastFurnaceRules.stoveBlown(stoves[onBlast], 1);
        }
        assertTrue(BlastFurnaceRules.stoveBlastK(stoves[onBlast]) < 320);
        // the top gas of the furnace is more than one stove needs
        Mixture gas = BlastFurnaceRules.solve(standard(1.1, 700, 1.15), 700, 7, 1).topGas();
        assertTrue(gas.amountOf(TRTRSubstances.CARBON_MONOXIDE) > 2 * BlastFurnaceRules.STOVE_CO_MOL);
    }

    // ---- cast iron

    @Test
    void greyAndWhiteIronBySilicon() {
        assertEquals(CastIron.Grade.GREY, CastIron.grade(Steelmaking.pig(10, 4.0, 1.5, 0, 0)));
        assertEquals(CastIron.Grade.WHITE, CastIron.grade(Steelmaking.pig(10, 4.0, 0.6, 0, 0)));
        assertFalse(CastIron.machinable(Steelmaking.pig(10, 4.0, 0.6, 0, 0)));
        assertEquals(1.5, CastIron.siliconPercent(Steelmaking.pig(10, 4.0, 1.5, 0, 0)), 1e-6);
        assertEquals(5.5, CastIron.HARDNESS);
        assertEquals(80, CastIron.Casting.ANVIL.ironMol());
        Mixture portion = CastIron.portion(Steelmaking.pig(100, 4.0, 1.5, 0, 0), 20);
        assertEquals(20, IronProperties.ironMol(portion), 1e-9);
        assertEquals(4.0, IronProperties.carbonPercent(portion), 0.1);
    }

    // ---- steelmaking

    private static int blowUntil(Mixture[] bath, Cell.Lining lining, Steelmaking.Phase stopAt, int limit) {
        int seconds = 0;
        while (Steelmaking.phase(bath[0], lining) != stopAt && seconds < limit) {
            bath[0] = Steelmaking.blowSecond(bath[0], lining, Steelmaking.blowOxygen(bath[0], 1));
            seconds++;
        }
        return seconds;
    }

    @Test
    void converterFlameTimeline() {
        Mixture[] bath = {Steelmaking.standardPig(1000)};
        assertEquals(Steelmaking.Phase.SILICON, Steelmaking.phase(bath[0], Cell.Lining.ACIDIC));
        int silicon = blowUntil(bath, Cell.Lining.ACIDIC, Steelmaking.Phase.CARBON, 200);
        assertEquals(30, silicon, 2, "silicon and manganese period");
        assertEquals(0, bath[0].amountOf(IronworksChemistry.SILICON), 1e-6);
        int carbon = blowUntil(bath, Cell.Lining.ACIDIC, Steelmaking.Phase.END, 200);
        assertEquals(80, silicon + carbon, 3, "the flame drops at about 80 s");
        assertTrue(Steelmaking.carbonPercent(bath[0]) < 0.1);
        assertEquals(1900, Steelmaking.blowTemperature(Steelmaking.standardPig(1000), bath[0]), 60, "the blow heats itself");
        double ironAtEnd = bath[0].amountOf(TRTRSubstances.IRON);
        assertEquals(1000, ironAtEnd, 5, "the iron burnt in the silicon period is won back by the carbon");
        // overblow: iron burns, the steel takes up oxygen
        int over = blowUntil(bath, Cell.Lining.ACIDIC, Steelmaking.Phase.OVERBLOWN, 200);
        assertTrue(over >= 3 && over <= 10, "a few seconds of grace, got " + over);
        assertTrue(bath[0].amountOf(TRTRSubstances.IRON) < ironAtEnd - 10);
        assertTrue(IronProperties.slagPercent(Steelmaking.steel(bath[0])) > 1.5, "oxide inclusions make the steel brittle");
    }

    @Test
    void acidConverterKeepsPhosphorusBasicOneSlagsIt() {
        Mixture pig = Steelmaking.pig(1000, 3.8, 0.6, 1.0, 1.8);
        double phosphorus = pig.amountOf(IronworksChemistry.PHOSPHORUS);
        Mixture[] acid = {pig};
        blowUntil(acid, Cell.Lining.ACIDIC, Steelmaking.Phase.END, 300);
        assertEquals(phosphorus, acid[0].amountOf(IronworksChemistry.PHOSPHORUS), 1e-9);

        Mixture[] basic = {pig.plus(TRTRSubstances.CALCIUM_OXIDE, 120)};
        int toCarbonEnd = blowUntil(basic, Cell.Lining.BASIC, Steelmaking.Phase.AFTERBLOW, 300);
        assertTrue(toCarbonEnd > 40);
        int afterblow = blowUntil(basic, Cell.Lining.BASIC, Steelmaking.Phase.END, 300);
        assertTrue(afterblow > 5, "the afterblow takes its time");
        assertEquals(0, basic[0].amountOf(IronworksChemistry.PHOSPHORUS), 1e-6);
        Mixture slag = Steelmaking.slag(basic[0]);
        assertEquals(2 * phosphorus, slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE), 1e-6);
        assertTrue(Steelmaking.thomasPhosphate(slag) >= 10, "the slag is phosphate fertilizer");
        // a basic lining without lime holds nothing and is eaten by the silica
        Mixture[] bare = {pig};
        Mixture before = bare[0];
        bare[0] = Steelmaking.blowSecond(bare[0], Cell.Lining.BASIC, Steelmaking.blowOxygen(bare[0], 1));
        assertTrue(Steelmaking.liningAttack(bare[0], Cell.Lining.BASIC, before) > 0);
        assertEquals(0, Steelmaking.liningAttack(acid[0], Cell.Lining.ACIDIC, pig));
    }

    @Test
    void spiegelRecarburisesAndDeoxidises() {
        Mixture[] bath = {Steelmaking.standardPig(1000)};
        blowUntil(bath, Cell.Lining.ACIDIC, Steelmaking.Phase.OVERBLOWN, 300);
        double oxide = bath[0].amountOf(IronworksChemistry.WUSTITE);
        assertTrue(oxide > 0);
        Mixture spiegel = Steelmaking.spiegel();
        assertEquals(15, CastIron.massPercent(spiegel, Element.MN), 1e-6);
        assertEquals(5, CastIron.massPercent(spiegel, Element.C), 1e-6);
        Mixture treated = Steelmaking.recarburise(bath[0], spiegel.scaled(5));
        assertTrue(treated.amountOf(IronworksChemistry.WUSTITE) < oxide);
        double carbon = Steelmaking.carbonPercent(treated);
        assertTrue(carbon > 0.15 && carbon < 0.35, "five pieces of spiegel per 100 ingots give mild steel, got " + carbon);
        // carbon follows the amount added
        assertTrue(Steelmaking.carbonPercent(Steelmaking.recarburise(bath[0], spiegel.scaled(15))) > 2 * carbon);
        Mixture steel = Steelmaking.steel(treated);
        assertTrue(steel.amountOf(TRTRSubstances.SILICA) == 0 && steel.amountOf(IronworksChemistry.MANGANOUS_OXIDE) == 0);
    }

    @Test
    void puddlingTakesThirtyMinutesForTwentyIngots() {
        Mixture bath = Steelmaking.pig(200, 4.0, 1.0, 0, 0.3);
        assertEquals(1800, Steelmaking.puddleSeconds(bath), 1e-9);
        Mixture done = Steelmaking.puddled(bath, 1);
        assertEquals(0.05, IronProperties.carbonPercent(done), 1e-6);
        assertEquals(180, IronProperties.ironMol(done), 1e-6);
        assertEquals(0.2 * bath.amountOf(IronworksChemistry.PHOSPHORUS), done.amountOf(IronworksChemistry.PHOSPHORUS), 1e-9);
        assertEquals(0, done.amountOf(IronworksChemistry.SILICON));
        // taken out half way it is still steel-like
        double half = IronProperties.carbonPercent(Steelmaking.puddled(bath, 0.5));
        assertEquals(2.0, half, 0.1);
    }

    @Test
    void crucibleSteelHomogenisesCarbon() {
        Mixture wrought = IronProperties.withCarbonPercent(Mixture.of(293, TRTRSubstances.IRON, 20), 0.05)
                .plus(IronworksChemistry.FAYALITE, 0.3);
        Mixture pig = Steelmaking.pig(10, 4.0, 0, 0, 0);
        Mixture steel = Steelmaking.crucibleMelt(wrought.plusAll(pig));
        assertEquals(30, IronProperties.ironMol(steel), 1e-9);
        assertEquals(0, IronProperties.slagPercent(steel), 1e-9);
        double carbon = IronProperties.carbonPercent(steel);
        assertTrue(carbon > 1.2 && carbon < 1.5, "two parts wrought iron to one part pig: " + carbon);
        assertEquals(3, Steelmaking.CRUCIBLE_INGOTS);
        assertEquals(1850, Steelmaking.CRUCIBLE_MIN_K);
    }

    @Test
    void openHearthIsSlowAndControllable() {
        Mixture bath = Steelmaking.pig(1000, 4.0, 1.0, 0.5, 0).plusAll(
                IronProperties.withCarbonPercent(Mixture.of(1900, TRTRSubstances.IRON, 1000), 0.1));
        double start = Steelmaking.carbonPercent(bath);
        assertEquals(2.0, start, 0.15);
        Mixture slow = bath;
        for (int second = 0; second < 300; second++) slow = Steelmaking.openHearthSecond(slow, Cell.Lining.ACIDIC);
        assertEquals(start - 0.95, Steelmaking.carbonPercent(slow), 0.02, "half way after five minutes");
        assertEquals(0, slow.amountOf(IronworksChemistry.SILICON), 1e-6);
        for (int second = 0; second < 300; second++) slow = Steelmaking.openHearthSecond(slow, Cell.Lining.ACIDIC);
        assertEquals(start - 1.9, Steelmaking.carbonPercent(slow), 0.03, "ten minutes to the end");
        // ore speeds it up: Fe2O3 + 3C -> 2Fe + 3CO
        Mixture fed = Steelmaking.openHearthSecond(bath.plus(TRTRSubstances.HEMATITE, 10), Cell.Lining.ACIDIC);
        assertEquals(bath.amountOf(TRTRSubstances.IRON) + 20, fed.amountOf(TRTRSubstances.IRON), 1e-6);
        assertTrue(Steelmaking.carbonPercent(fed) < start - 0.03);
        assertEquals(200, Steelmaking.OPEN_HEARTH_INGOTS);
    }

    // ---- rolling

    @Test
    void rollingRules() {
        assertEquals(3000, Rolling.WATTS);
        assertEquals(3, Rolling.SECONDS);
        assertEquals(Rolling.Refusal.NONE, Rolling.check(Rolling.Product.RAIL, 2, 1300, 0, 2));
        assertEquals(Rolling.Refusal.NO_ROLLS, Rolling.check(Rolling.Product.RAIL, 2, 1300, 0, 1));
        assertEquals(Rolling.Refusal.TOO_FEW, Rolling.check(Rolling.Product.RAIL, 1, 1300, 0, 2));
        assertEquals(Rolling.Refusal.TOO_COLD, Rolling.check(Rolling.Product.RAIL, 2, 600, 0, 2));
        assertEquals(Rolling.Refusal.SLAGGY, Rolling.check(Rolling.Product.RAIL, 2, 1300, 2, 2), "rails need melted steel");
        assertEquals(Rolling.Refusal.NONE, Rolling.check(Rolling.Product.PLATE, 1, 1300, 2, 2), "wrought iron rolls into plate");
    }

    // ---- steam

    @Test
    void engineTable() {
        double[][] table = {{4_000, 0.01, 0}, {10_000, 0.04, 0.5}, {30_000, 0.08, 5}, {60_000, 0.12, 10}, {150_000, 0.18, 15}};
        for (Engine engine : Engine.values()) {
            double[] row = table[engine.ordinal()];
            assertEquals(row[0], engine.watts());
            assertEquals(row[1], engine.efficiency());
            assertEquals(row[2], engine.gaugeAtm());
        }
        // a Newcomen engine eats a piece of charcoal in about ten seconds
        assertEquals(9.75, SteamRules.fuelSeconds(Engine.ATMOSPHERIC, IronworksFuels.CHARCOAL_JOULES), 1e-9);
        assertEquals(13.2, SteamRules.fuelSeconds(Engine.WATT, IronworksFuels.COAL_JOULES), 1e-9);
        assertEquals(2, Engine.WATT.precision());
        assertEquals(3, Engine.HIGH_PRESSURE.precision());
        assertEquals(4, Engine.TURBINE.precision());
        assertTrue(Engine.TURBINE.generatorOnly());
        assertTrue(Engine.WATT.needsFlywheel());
        assertTrue(SteamRules.boilerServes(BoilerTier.COPPER, Engine.WATT));
        assertFalse(SteamRules.boilerServes(BoilerTier.COPPER, Engine.HIGH_PRESSURE));
        assertFalse(SteamRules.boilerServes(BoilerTier.WROUGHT_IRON, Engine.COMPOUND));
        assertTrue(SteamRules.boilerServes(BoilerTier.STEEL, Engine.TURBINE));
    }

    private static Boiler fired(BoilerTier tier, boolean valve) {
        Boiler boiler = new Boiler(tier);
        boiler.addWater(SteamRules.WATER_CAPACITY_MB, true);
        boiler.addFuel(1e12);
        boiler.setSafetyValve(valve);
        assertTrue(boiler.ignite());
        return boiler;
    }

    @Test
    void boilerFuelFollowsTheHeatValue() {
        Boiler boiler = fired(BoilerTier.COPPER, true);
        for (int second = 0; second < 300; second++) {
            assertEquals(SteamRules.Failure.NONE, boiler.step());
            boiler.draw(Engine.WATT, 1);
        }
        assertEquals(0.5, boiler.gaugeAtm(), 0.06, "working pressure");
        double before = boiler.fuelJoules();
        int running = 0;
        for (int second = 0; second < 132; second++) {
            boiler.step();
            if (boiler.draw(Engine.WATT, 1) >= 1) running++;
        }
        assertEquals(132, running);
        // 132 s of a Watt engine = 10 pieces of coal at 3.3 MJ
        assertEquals(10 * IronworksFuels.COAL_JOULES, before - boiler.fuelJoules(), 0.03 * 10 * IronworksFuels.COAL_JOULES);
    }

    @Test
    void boilerWithoutSafetyValveBurstsWhenTheLoadDrops() {
        for (boolean valve : new boolean[] {true, false}) {
            Boiler boiler = fired(BoilerTier.COPPER, valve);
            for (int second = 0; second < 300; second++) {
                assertEquals(SteamRules.Failure.NONE, boiler.step(), "steady running is safe with or without a valve");
                boiler.draw(Engine.WATT, 1);
            }
            SteamRules.Failure failure = SteamRules.Failure.NONE;
            double vented = 0;
            for (int second = 0; second < 200 && failure == SteamRules.Failure.NONE; second++) {
                failure = boiler.step(); // the engine has stopped drawing
                vented += boiler.vented();
            }
            if (valve) {
                assertEquals(SteamRules.Failure.NONE, failure);
                assertTrue(vented > 0, "the safety valve blows off");
                assertTrue(boiler.gaugeAtm() <= 0.5 * SteamRules.SAFETY_VALVE_FACTOR + 1e-9);
            } else {
                assertEquals(SteamRules.Failure.OVERPRESSURE, failure);
                assertTrue(boiler.explosionPower() > 2);
            }
        }
        // raising steam with no engine at all does not burst the boiler
        Boiler idle = fired(BoilerTier.WROUGHT_IRON, false);
        for (int second = 0; second < 600; second++) assertEquals(SteamRules.Failure.NONE, idle.step());
        assertEquals(5, idle.gaugeAtm(), 0.1);
    }

    @Test
    void boilerRunsDryAndScalesUp() {
        Boiler boiler = new Boiler(BoilerTier.COPPER);
        boiler.addWater(5, true);
        boiler.addFuel(1e12);
        boiler.ignite();
        SteamRules.Failure failure = SteamRules.Failure.NONE;
        int seconds = 0;
        boolean stopped = false;
        while (failure == SteamRules.Failure.NONE && seconds < 500) {
            failure = boiler.step();
            if (boiler.draw(Engine.ATMOSPHERIC, 1) <= 0 && seconds > 20) stopped = true;
            seconds++;
        }
        assertTrue(stopped, "no water, no steam: the engine stops first");
        assertEquals(SteamRules.Failure.DRY, failure, "then the dry boiler bursts");

        // hard water: 2% per hour, bursting at 50%; soda keeps it clean
        Boiler hard = new Boiler(BoilerTier.COPPER);
        hard.addWater(4000, false);
        assertTrue(hard.hardWater());
        hard.addFuel(1e15);
        hard.setSafetyValve(true);
        hard.ignite();
        for (int second = 0; second < 3600; second++) {
            hard.step();
            hard.draw(Engine.WATT, 1);
            hard.addWater(1, false);
        }
        assertEquals(0.02, hard.scale(), 1e-4);
        hard.descale();
        assertEquals(0, hard.scale());
        hard.soften();
        for (int second = 0; second < 600; second++) {
            hard.step();
            hard.draw(Engine.WATT, 1);
        }
        assertEquals(0, hard.scale());
        assertEquals(25 * 3600, SteamRules.SCALE_LIMIT / SteamRules.SCALE_PER_SECOND, 1e-6);
        // topping up soft water with hard water makes it hard again
        hard.addWater(1, false);
        assertTrue(hard.hardWater());
    }

    // ---- machine tools

    @Test
    void machineToolTable() {
        assertEquals(1, MachineTools.Tool.TREADLE_LATHE.precision());
        assertTrue(MachineTools.Tool.TREADLE_LATHE.humanPowered());
        assertEquals(600, MachineTools.Tool.BORING_MILL.watts());
        assertEquals(2, MachineTools.Tool.BORING_MILL.precision());
        assertEquals(500, MachineTools.Tool.SCREW_LATHE.watts());
        assertEquals(800, MachineTools.Tool.PLANER.watts());
        assertEquals(3, MachineTools.Tool.PLANER.precision());
        assertEquals(500, MachineTools.Tool.GRINDER.watts());
        assertEquals(4, MachineTools.Tool.GRINDER.precision());
        // the lathe improves on its own lead screw, one grade per generation, up to 3
        assertEquals(0, MachineTools.screwLathePrecision(0));
        assertEquals(2, MachineTools.screwLathePrecision(1));
        assertEquals(3, MachineTools.screwLathePrecision(2));
        assertEquals(3, MachineTools.screwLathePrecision(3));
    }
}
