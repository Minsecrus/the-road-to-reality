package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** Ground water: a well draws the table down round it, the rain and the river fill it again, and none is made or lost (docs/058). */
class AquiferTest {
    private static long at(int x, int z) {
        return (long) z << 32 | x & 0xFFFFFFFFL;
    }

    /** Valley fill with a river along x = 5. */
    private static final class Valley implements Aquifer.Land {
        final Aquifer.Ground ground;
        double rain;

        Valley(Aquifer.Ground ground, double rain) {
            this.ground = ground;
            this.rain = rain;
        }

        @Override
        public Aquifer.Ground ground(long cell) {
            return ground;
        }

        @Override
        public boolean open(long cell) {
            return (int) cell == 5;
        }

        @Override
        public double recharge(long cell) {
            return rain;
        }

        @Override
        public long beside(long cell, int side) {
            int x = (int) cell, z = (int) (cell >> 32);
            return side == 0 ? at(x + 1, z) : side == 1 ? at(x - 1, z) : side == 2 ? at(x, z + 1) : at(x, z - 1);
        }
    }

    @Test
    void aWellDrawsACone() {
        Valley valley = new Valley(Aquifer.Ground.FILL, 200);
        Aquifer aquifer = new Aquifer(valley);
        double[] rain = new double[1], river = new double[1];
        Aquifer.Captured captured = (cell, rate) -> {
            if ((int) cell == 5) river[0] += 5 * rate; else rain[0] += 5 * rate;
        };
        double pumped = 0;
        for (int second = 0; second < 3000; second += 5) {
            aquifer.take(at(0, 0), 5 * 100);
            pumped += 5 * 100;
            aquifer.step(5, captured);
        }
        double here = aquifer.lowered(at(0, 0)), near = aquifer.lowered(at(-1, 0)), far = aquifer.lowered(at(-4, 0)), riverward = aquifer.lowered(at(3, 0));
        assertTrue(here > 1 && here < 5 && here > near && near > far && far > 0.001, here + ", " + near + ", " + far);
        assertTrue(riverward < aquifer.lowered(at(-3, 0)), "The river holds the table up: " + riverward);
        double stored = 0;
        for (double lower : aquifer.saved().values()) stored += lower * Aquifer.Ground.FILL.storage;
        assertEquals(pumped, stored + rain[0] + river[0], 0.005 * pumped, "Every bucket came out of the ground, the rain or the river");
        assertTrue(river[0] > 0.01 * pumped && rain[0] > 0.1 * pumped, "river " + river[0] + ", rain " + rain[0]);

        Aquifer read = new Aquifer(valley);
        aquifer.saved().forEach(read::restore);
        assertEquals(here, read.lowered(at(0, 0)), 1e-9);
        for (int second = 0; second < 1200; second += 5) read.step(5, captured);
        assertTrue(read.lowered(at(0, 0)) < 0.3 * here, "A day later most of it is back: " + read.lowered(at(0, 0)));
        for (int second = 0; second < 20_000; second += 5) read.step(5, captured);
        assertTrue(read.isEmpty(), "and in the end nobody can tell");

        // Tight rock: the same pump draws it much deeper.
        Aquifer rock = new Aquifer(new Valley(Aquifer.Ground.ROCK, 200));
        for (int second = 0; second < 3000; second += 5) {
            rock.take(at(0, 0), 5 * 100);
            rock.step(5, (cell, rate) -> {});
        }
        assertTrue(rock.lowered(at(0, 0)) > 3 * here, "On the hill it falls " + rock.lowered(at(0, 0)));
    }

    @Test
    void howLongAWellTakesToFill() {
        double yield = Aquifer.wellYield(1.4, 1, Aquifer.Ground.FILL);
        assertTrue(yield > 1.2 && yield < 1.4, "The wall is what holds it back: " + yield);
        assertTrue(Aquifer.wellYield(1000, 1, Aquifer.Ground.ROCK) < 15, "In tight rock no wall can be too open");
        double level = 60, seconds = 0;
        while (level < 63) {
            level += yield * (64 - level) / 1000;
            seconds++;
        }
        assertEquals(seconds, Aquifer.refillSeconds(yield, 1, 60, 63, 64), 0.01 * seconds);
        assertTrue(Double.isInfinite(Aquifer.refillSeconds(yield, 1, 60, 64, 64)), "It never quite gets there");

        // A mine fills slower and slower, and a second level above the sump buys time.
        Map<Integer, double[]> mine = new HashMap<>();
        for (int y = 20; y < 24; y++) mine.put(y, new double[] {10, 0.3});
        double first = MineWater.floodSeconds(mine, 50, 20, 21), last = MineWater.floodSeconds(mine, 50, 23, 24);
        assertTrue(first > 0 && last > first && MineWater.floodSeconds(mine, 50, 20, 24) > 3.9 * first, first + ", " + last);
    }
}
