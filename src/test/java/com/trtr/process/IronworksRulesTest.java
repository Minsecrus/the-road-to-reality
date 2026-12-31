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

    /** 每种料、每种炉高和风量：铁、磷、硅、钙、锰、硫都在铁水和渣里。（焦炭硫化亚铁里的那点铁不算在炉料的铁里。） */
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
                        assertEquals(BlastFurnaceRules.ironMol(burden.all()) * result.fraction(), out.get(Element.FE), 1e-9);
                    }
                }
            }
        }
        assertEquals(State.RUNNING, BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 1).state());
        assertEquals(State.FROZEN, BlastFurnaceRules.solve(standard(2.0, 293, 1.5), 293, 7, 1).state(), "too much lime");
        assertEquals(State.IDLE, BlastFurnaceRules.solve(standard(2.0, 293, 1.15), 293, 7, 0).state(), "no blast");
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
    }

    /** 转炉和平炉里只有碳（和吹进来的氧）进出；带石灰的碱性衬把磷全数送进渣，酸性衬一点也留不住。 */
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
            assertEquals(lining == Cell.Lining.BASIC ? 2 * pig.amountOf(IronworksChemistry.PHOSPHORUS) : 0,
                    slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE), 1e-5, "phosphate slag, " + lining);
        }
    }

    @Test
    void boilerFuelFollowsTheHeatValue() {
        Boiler boiler = new Boiler(BoilerTier.COPPER);
        boiler.addWater(SteamRules.WATER_CAPACITY_MB, true);
        boiler.addFuel(1e12);
        boiler.setSafetyValve(true);
        assertTrue(boiler.ignite());
        for (int second = 0; second < 300; second++) {
            assertEquals(SteamRules.Failure.NONE, boiler.step());
            boiler.draw(Engine.WATT, 1);
        }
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
}
