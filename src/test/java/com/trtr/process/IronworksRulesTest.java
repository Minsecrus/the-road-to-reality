package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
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

/** 焦炭、鼓风炉、炼钢、锅炉的物料账和能量账（docs/014）。 */
class IronworksRulesTest {
    @Test
    void cokingAccountsForCarbonAshAndSulfur() {
        for (Mixture coal : new Mixture[] {Coking.coal(), CoalWashing.washedCoal()}) {
            for (Coking.Method method : Coking.Method.values()) {
                Mixture coke = Coking.coke(coal, method);
                Coking.Batch batch = Coking.batch(10, method, coal);
                double pieces = batch.coke() + batch.breeze();
                assertEquals(10 * coal.amountOf(TRTRSubstances.SILICA), pieces * coke.amountOf(TRTRSubstances.SILICA), 1e-9);
                assertEquals(10 * Coking.sulfurMol(coal), pieces * Coking.sulfurMol(coke) + batch.sulfurToAirMol(), 1e-9);
                assertTrue(pieces * coke.amountOf(TRTRSubstances.CARBON) <= 10 * coal.amountOf(TRTRSubstances.CARBON) + 1e-9, method + " makes carbon");
            }
        }
    }

    private static Burden standard(double cokeRate, double blastK, double basicity) {
        return BlastFurnaceRules.burden(BlastFurnaceRules.standardOre(), Coking.coke(), cokeRate, blastK, basicity);
    }

    /** 每种料、每种炉高和风量：铁、磷、硅、钙、锰、硫都在铁水和渣里。 */
    @Test
    void blastFurnaceSolverConservesTheBurden() {
        Burden manganese = standard(2.2, 293, 1.15);
        manganese = new Burden(manganese.ore().plus(IronworksChemistry.PYROLUSITE, 1), manganese.coke(), manganese.flux());
        for (Burden burden : new Burden[] {standard(2.0, 293, 1.15), standard(2.3, 293, 0.6), standard(1.1, 293, 1.0), manganese}) {
            for (double blastK : new double[] {293, 700}) {
                for (int height = BlastFurnaceRules.MIN_HEIGHT; height <= BlastFurnaceRules.MAX_HEIGHT; height += 2) {
                    for (double ratio : new double[] {0.4, 1}) {
                        Result result = BlastFurnaceRules.solve(burden, blastK, height, ratio);
                        if (result.state() != State.RUNNING) continue;
                        Atoms in = Atoms.of(burden.all().scaled(result.fraction()));
                        Atoms out = Atoms.of(result.hotMetal(), result.slag());
                        for (Element element : new Element[] {Element.P, Element.SI, Element.CA, Element.MN, Element.S}) {
                            assertEquals(in.get(element), out.get(element), 1e-9, element + " at basicity " + result.basicity());
                        }
                        assertEquals(in.get(Element.FE), out.get(Element.FE), 1e-9);
                    }
                }
            }
        }
        assertEquals(State.RUNNING, BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 1).state());
        assertEquals(State.FROZEN, BlastFurnaceRules.solve(standard(2.0, 293, 1.5), 293, 7, 1).state(), "too much lime");
        assertEquals(State.IDLE, BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 0).state(), "no blast");
    }

    private static double air(double stoveK) {
        return BlastFurnaceRules.blastOxygen(BlastFurnaceRules.stoveBlastK(stoveK), 1) * BlastFurnaceRules.AIR_PER_O2;
    }

    @Test
    void pairedStovesKeepTheBlastAt700K() {
        double[] stoves = {Heat.AMBIENT_K, Heat.AMBIENT_K};
        int onBlast = 0;
        double lowest = Double.MAX_VALUE;
        for (int second = 0; second < 3000; second++) {
            onBlast = BlastFurnaceRules.stoveOnBlast(stoves[0], stoves[1], onBlast);
            stoves[onBlast] = BlastFurnaceRules.stoveBlown(stoves[onBlast], air(stoves[onBlast]), Heat.AMBIENT_K);
            stoves[1 - onBlast] = BlastFurnaceRules.stoveHeated(stoves[1 - onBlast], BlastFurnaceRules.STOVE_CO_MOL, Heat.AMBIENT_K);
            if (second > 600) {
                lowest = Math.min(lowest, BlastFurnaceRules.stoveBlastK(stoves[onBlast]));
            }
        }
        assertEquals(700, lowest, 5, "once warmed up the pair never lets the blast fall below 700 K");
        // without gas they run down to cold blast
        for (int second = 0; second < 3000; second++) {
            onBlast = BlastFurnaceRules.stoveOnBlast(stoves[0], stoves[1], onBlast);
            stoves[onBlast] = BlastFurnaceRules.stoveBlown(stoves[onBlast], air(stoves[onBlast]), Heat.AMBIENT_K);
        }
        assertTrue(BlastFurnaceRules.stoveBlastK(stoves[onBlast]) < 320);
    }

    /** 转炉和平炉里只有碳（和吹进来的氧）进出；带石灰的碱性衬把磷大半送进渣，酸性衬一点也留不住。 */
    @Test
    void steelmakingLosesOnlyCarbon() {
        Mixture pig = Steelmaking.pig(1000, 3.8, 0.6, 1.0, 1.8).plus(IronworksChemistry.VANADIUM, 2);
        Mixture limed = pig.plus(TRTRSubstances.CALCIUM_OXIDE, 120);
        for (Cell.Lining lining : new Cell.Lining[] {Cell.Lining.ACIDIC, Cell.Lining.BASIC}) {
            Mixture bath = limed;
            Mixture hearth = limed.plus(TRTRSubstances.HEMATITE, 10);
            Atoms hearthBefore = Atoms.of(hearth);
            boolean ended = false;
            for (int second = 0; second < 600; second++) {
                if (Steelmaking.phase(bath, lining) != Steelmaking.Phase.OVERBLOWN) {
                    bath = Steelmaking.blowSecond(bath, lining, Steelmaking.blowOxygen(bath, 1));
                    ended |= Steelmaking.phase(bath, lining) == Steelmaking.Phase.END;
                }
                hearth = Steelmaking.openHearthSecond(hearth, lining);
            }
            assertTrue(ended, "the flame drops before the iron burns");
            assertEquals(Steelmaking.Phase.OVERBLOWN, Steelmaking.phase(bath, lining));
            Atoms.assertConserved(Atoms.of(limed), Atoms.of(bath), "converter, " + lining, Element.O, Element.C);
            Atoms.assertConserved(hearthBefore, Atoms.of(hearth), "open hearth, " + lining, Element.O, Element.C);
            assertTrue(Steelmaking.carbonPercent(bath) < 0.1 && Steelmaking.carbonPercent(hearth) < Steelmaking.carbonPercent(pig));

            Mixture treated = Steelmaking.recarburise(bath, Steelmaking.spiegel().scaled(5));
            Atoms.assertConserved(Atoms.of(bath, Steelmaking.spiegel().scaled(5)), Atoms.of(treated), "spiegel, " + lining);
            assertTrue(Steelmaking.oxidePercent(treated) < Steelmaking.oxidePercent(bath));
            Mixture slag = Steelmaking.slag(bath);
            Atoms.assertConserved(Atoms.of(bath), Atoms.of(Steelmaking.steel(bath), slag), "tapping, " + lining);
            double slagged = slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE) / (2 * pig.amountOf(IronworksChemistry.PHOSPHORUS));
            assertTrue(lining == Cell.Lining.BASIC ? slagged > 0.85 : slagged == 0, "phosphate slag, " + lining + ": " + slagged);
        }
    }

    /** A fan under the grate: more coal burnt, more steam, and each coal worth a little less. It stops, and the fire is back to what the chimney draws. */
    @Test
    void aFanMakesTheBoilerSteamHarder() {
        double[] steam = new double[2], coal = new double[2];
        for (int fan = 0; fan < 2; fan++) {
            Boiler boiler = new Boiler(BoilerTier.STEEL);
            boiler.addWater(SteamRules.WATER_CAPACITY_MB, true);
            boiler.setSafetyValve(true);
            for (int i = 0; i < 400; i++) boiler.addFuel(FurnaceFuel.COAL);
            assertTrue(boiler.ignite());
            for (int second = 0; second < 600; second++) {
                if (fan > 0) boiler.blow(6.4);
                boiler.addWater(SteamRules.WATER_CAPACITY_MB - boiler.waterMb(), true);
                double before = boiler.fuelJoules();
                boiler.step();
                if (second >= 300) coal[fan] += before - boiler.fuelJoules();
                double taken = boiler.bleed(1e6);
                if (second >= 300) steam[fan] += taken;
            }
            boiler.step();
            assertTrue(boiler.fireWatts() <= BoilerTier.STEEL.maxFireWatts() + 1 && !boiler.blown(), "Without the fan it burns what the chimney draws: " + boiler.fireWatts());
        }
        assertTrue(coal[1] > 1.35 * coal[0] && coal[1] < 1.6 * coal[0], "Half as much again on the grate: " + coal[1] / coal[0]);
        assertTrue(steam[1] > 1.2 * steam[0] && steam[1] / coal[1] < 0.95 * steam[0] / coal[0], "and not quite as much more steam: " + steam[1] / steam[0]);
    }

    @Test
    void boilerFuelFollowsTheHeatValue() {
        Boiler boiler = new Boiler(BoilerTier.COPPER);
        boiler.addWater(SteamRules.WATER_CAPACITY_MB, true);
        for (int i = 0; i < 200; i++) boiler.addFuel(FurnaceFuel.COAL);
        boiler.setSafetyValve(true);
        assertTrue(boiler.ignite());
        for (int second = 0; second < 300; second++) {
            assertEquals(SteamRules.Failure.NONE, boiler.step());
            boiler.draw(Engine.WATT, 1);
        }
        double before = boiler.fuelJoules(), water = boiler.waterMb();
        int running = 0;
        for (int second = 0; second < 132; second++) {
            boiler.step();
            if (boiler.draw(Engine.WATT, 1) >= 1) running++;
        }
        assertEquals(132, running);
        // The coal burnt is the shaft work over the efficiency, and the water gone is the steam that was not condensed again.
        double burnt = 132 * Engine.WATT.watts() / Engine.WATT.efficiency();
        assertEquals(burnt, before - boiler.fuelJoules(), 0.09 * burnt); // a little more: the water from the hot well has to be brought back to the boil
        double steam = burnt * BoilerTier.COPPER.heatShare() / Solutions.VAPORISATION_J_PER_MB;
        assertEquals(steam * (1 - Engine.WATT.condensateReturn()), water - boiler.waterMb(), 0.1 * steam);
        // What went up the chimney: its carbon is the coal's, and it carries the heat the water did not take.
        com.trtr.chem.Mixture smoke = boiler.flueGas();
        double coal = boiler.fireWatts() / FurnaceFuel.COAL.joules();
        assertEquals(coal * FurnaceFuel.COAL.carbonMol(), smoke.amountOf(com.trtr.chem.TRTRSubstances.CARBON_DIOXIDE)
                + smoke.amountOf(com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE), 1e-6);
        assertEquals(boiler.fireWatts() * (1 - BoilerTier.COPPER.heatShare()),
                Combustion.gasJoulesPerK(smoke) * (smoke.temperatureK() - com.trtr.chem.Heat.AMBIENT_K), 0.02 * boiler.fireWatts());
    }
}
