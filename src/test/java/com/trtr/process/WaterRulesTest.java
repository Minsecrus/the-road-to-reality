package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import org.junit.jupiter.api.Test;

/** The one water ledger (docs/058): where water runs, what it carries, and that lifting it never pays. */
class WaterRulesTest {
    /** Sea in the west, a river with a fork, all else land; the fork joins at x = 20. */
    private static final Drainage.Terrain FORK = (x, z) -> new Drainage.Spot(
            x < 0 ? Drainage.Ground.SEA
                    : x <= 20 && Math.abs(z) <= 1 || x > 20 && x < 70 && (Math.abs(z - (x - 20) / 2) <= 1 || Math.abs(z + (x - 20) / 2) <= 1)
                            ? Drainage.Ground.RIVER : Drainage.Ground.LAND, 300);

    @Test
    void everyDropReachesTheSeaAndRiversGrowDownstream() {
        Drainage.Map map = Drainage.survey(FORK, 0, -64, 128, 32, 64);
        for (int x = 0; x < 128; x++) {
            for (int z = -64; z < 64; z++) {
                int atX = x, atZ = z, steps = 0;
                while (map.covers(atX, atZ) && map.ground(atX, atZ) != Drainage.Ground.SEA) {
                    int way = map.direction(atX, atZ);
                    assertTrue(way >= 0 && steps++ < 1000, "No way to the sea from " + x + "," + z);
                    int nextX = atX + Drainage.dx(way), nextZ = atZ + Drainage.dz(way);
                    if (map.covers(nextX, nextZ) && map.ground(nextX, nextZ) != Drainage.Ground.SEA) {
                        assertTrue(map.flowMb(nextX, nextZ) > map.flowMb(atX, atZ), "A river only grows on its way down");
                        assertTrue(map.rise(nextX, nextZ) <= map.rise(atX, atZ) + 1e-6, "and only falls");
                    }
                    atX = nextX;
                    atZ = nextZ;
                }
            }
        }
        double trunk = main(map, 10, 0), north = main(map, 50, 15), south = main(map, 50, -15);
        assertTrue(north > 0.1 * trunk && south > 0.1 * trunk && north + south < trunk, "Two arms make one river: " + north + " + " + south + " < " + trunk);

        // A neighbouring tile surveyed on its own says the same about the seam.
        Drainage.Map beside = Drainage.survey(FORK, 32, -32, 64, 64, 64);
        for (int z = -30; z < 30; z++) assertEquals(map.direction(40, z), beside.direction(40, z), "Tiles agree where they meet, z = " + z);
        assertTrue(Drainage.runoffMm(299.4, 0) < 1 && Drainage.runoffMm(300.6, 0.9) > 3 * Drainage.runoffMm(288.8, 0.4), "Deserts give no river, jungles plenty");
    }

    /** The most water in any cell of the river near (x, z). */
    private static double main(Drainage.Map map, int x, int z) {
        double most = 0;
        for (int dz = -2; dz <= 2; dz++) most = Math.max(most, map.flowMb(x, z + dz));
        return most;
    }

    /** A straight river of ten cells, 9 the mouth, 720 blocks a second. */
    private static final class Straight implements WaterLedger.Network {
        @Override
        public long next(long cell) {
            return cell < 9 ? cell + 1 : WaterLedger.NOWHERE;
        }

        @Override
        public Drainage.Ground ground(long cell) {
            return Drainage.Ground.RIVER;
        }

        @Override
        public double naturalMb(long cell) {
            return 720_000;
        }
    }

    @Test
    void whatIsTakenIsMissingDownstreamAndNobodyIsGivenItTwice() {
        WaterLedger river = new WaterLedger(new Straight());
        long a = 100, b = 101, back = -100;
        river.use(a, 3, 500_000, 0);
        assertEquals(720_000, river.flow(2, b, 0), 1e-6, "Nothing is missing above the intake");
        assertEquals(220_000, river.flow(3, b, 0), 1e-6, "The next one at the same reach gets what is left");
        assertEquals(720_000, river.flow(3, a, 0), 1e-6, "The one who takes it may go on taking it");
        assertEquals(220_000, river.flow(9, b, 0), 1e-6, "and so it stays down to the mouth");
        river.use(back, 6, -500_000, 0);
        assertEquals(220_000, river.flow(5, b, 0), 1e-6, "Between intake and tail race the river runs low");
        assertEquals(720_000, river.flow(6, b, 0), 1e-6, "below the tail race it is whole again");
        river.use(a, 3, 100_000, 10);
        assertEquals(620_000, river.flow(4, b, 10), 1e-6, "Reporting again changes the figure, it does not add to it");
        assertEquals(720_000, river.flow(9, b, 200), 1e-6, "Gone quiet, they take nothing");
    }

    @Test
    void whatGoesIntoTheRiverComesOutAtTheMouthNoMoreNoLess() {
        WaterLedger river = new WaterLedger(new Straight());
        double mud = 10;
        river.put(2, Solution.of(1000, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 10_000), Mixture.of(Heat.AMBIENT_K, LeadSilverSubstances.MERCURY, mud), Heat.AMBIENT_K), 0, 0, false, 0);
        // Everything the mouth carries past in a second, drawn by somebody who empties the river there.
        double acid = 0;
        for (int second = 0; second < 3000; second++) {
            Solution water = river.drawRunning(9, 720_000, 288, true, second * 20L);
            acid += water.solutes().amountOf(FluidSubstances.SULFURIC_ACID);
            if (second == 0) assertTrue(acid > 1, "It is there at once, thin: " + acid);
        }
        assertEquals(10_000, acid, 150, "All of the acid passes the mouth"); // one-second steps against a 60 s flush
        WaterLedger.Reading above = river.read(1, 0), here = river.read(2, 60_000);
        assertTrue(above.solids().isEmpty() && here.solids().amountOf(LeadSilverSubstances.MERCURY) > 0.4 * mud, "The mercury lies where it was tipped");
        assertTrue(river.read(3, 60_000).solids().amountOf(LeadSilverSubstances.MERCURY) > 0, "and a little further down");

        // A still pool: what is scooped out is gone from it, and warm water is warm for everybody.
        WaterLedger pool = new WaterLedger(new Straight());
        pool.put(50, Solution.of(0, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SODIUM_CHLORIDE, 8), Heat.AMBIENT_K), 0, 4184 * 4 * 10, true, 0);
        Solution pail = pool.drawStill(50, 1000, 4000, 1, 288, true, 0);
        assertEquals(2, pail.solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE), 1e-9, "A quarter of the water, a quarter of the salt");
        assertEquals(298, pail.temperatureK(), 1e-6, "40 kJ/K of pool and 10 K worth of heat");
        assertEquals(6, pool.read(50, 0).dissolved().amountOf(FluidSubstances.SODIUM_CHLORIDE), 1e-9, "The rest stays");
        double units = pool.remove(50, substance -> true, (dissolved, solids) -> dissolved.totalMoles(), 4, 0);
        assertEquals(4, units, 1e-9);
        assertEquals(2, pool.read(50, 0).dissolved().totalMoles(), 1e-9, "Treatment takes out what it says");
    }

    /** A big river thins what it is given, and still the bank below the outfall tells: metal stays in the mud there, acid hugs the shore. */
    @Test
    void aBigRiverDoesNotHideAFactory() {
        WaterLedger river = new WaterLedger(new Straight()); // ten cubic metres a second
        int day = PollutionRules.TICKS_PER_DAY;
        double halfway = 0;
        for (long now = 0; now < 10 * day; now += 200) { // a fortieth of a mole a second of blue liquor
            river.put(2, Solution.of(1000, Mixture.of(Heat.AMBIENT_K, FluidSubstances.COPPER_SULFATE, 0.25), Heat.AMBIENT_K), 0, 0, false, now);
            if (now == 5 * day) halfway = river.read(2, now).solids().amountOf(FluidSubstances.COPPER_SULFATE);
        }
        double copper = river.read(2, 10 * day).solids().amountOf(FluidSubstances.COPPER_SULFATE);
        assertTrue(copper > 30 && copper < 0.3 * 0.6 * 0.25 * 1200, "Ten days of it lie in the bed: " + copper);
        assertTrue(PollutionRules.severity(PollutionRules.tailingsUnits(copper, copper), PollutionRules.WATER_ONSET, PollutionRules.WATER_FULL) > 0.5, "enough to hurt the fishing");
        double left = river.read(2, 22 * day).solids().totalMoles(), rate = Math.log(copper / left) / 12;
        assertTrue(left > 0.45 * copper, "and half of it is still there twelve days after they stop");
        // So much a day comes in and a fixed share goes: the same share that it dies away by afterwards says how it built up.
        assertEquals((1 - Math.exp(-10 * rate)) / (1 - Math.exp(-5 * rate)), copper / halfway, 0.02 * copper / halfway, "ten days against five");
        double gone = river.remove(2, WaterLedger::heavy, (dissolved, solids) -> solids.totalMoles(), 10, 22 * day);
        assertEquals(10, gone, 1e-9, "unless somebody takes it out");

        WaterLedger fresh = new WaterLedger(new Straight());
        fresh.put(2, Solution.of(1000, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 100), Heat.AMBIENT_K), 0, 0, false, 0);
        double shore = fresh.read(2, 0).dissolved().totalMoles(), below = fresh.read(8, 0).dissolved().totalMoles();
        assertTrue(shore > 2 * below && below > 0, "The plume hugs the bank before it is mixed: " + shore + ", " + below);
        assertEquals(1, WaterLedger.mixed(0, WaterScale.mbPerSecond(0.2)), 1e-9, "A brook is mixed at once");
    }

    /** One scale for all: whatever the height, a pump costs more than the best wheel or turbine gives back. */
    @Test
    void liftingWaterAndLettingItFallAgainAlwaysLoses() {
        for (int head = 1; head <= 320; head++) {
            Map<String, double[]> pumps = new HashMap<>();
            pumps.put("chain", new double[] {MechanicalPower.PUMP_MB_PER_SECOND, MechanicalPower.pump(head)});
            pumps.put("piston", new double[] {MineWater.PISTON_MB_PER_SECOND, MineWater.pistonWatts(head)});
            for (Map.Entry<String, double[]> pump : pumps.entrySet()) {
                double water = pump.getValue()[0], spent = pump.getValue()[1];
                double best = Math.max(WaterScale.turbineWatts(water, head), WaterScale.overshotWatts(water, head));
                assertTrue(best < 0.6 * spent, pump.getKey() + " at " + head + ": " + spent + " W up, " + best + " W down");
            }
        }
        assertEquals(0.545, WaterScale.pumpEfficiency(100, 8, MechanicalPower.pump(8)), 0.01, "An old pump is about half efficient");
        assertEquals(400, WaterScale.overshotWatts(WaterScale.overshotIntakeMb(), 1), 1, "A full bucket wheel gives 400 W for a block of head");
        double brook = WaterScale.mbPerSecond(1), stream = WaterScale.mbPerSecond(10);
        double small = WaterScale.undershotWatts(WaterScale.undershotIntakeMb(WaterScale.speed(brook, brook)), WaterScale.speed(brook, brook));
        double big = WaterScale.undershotWatts(WaterScale.undershotIntakeMb(WaterScale.speed(stream, stream)), WaterScale.speed(stream, stream));
        assertTrue(small > 100 && big > small && big < 1000, "A bigger river turns the wheel harder: " + small + " W, " + big + " W");
    }
}
