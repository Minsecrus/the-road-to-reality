package com.trtr.process.geo;

import static org.junit.jupiter.api.Assertions.*;

import java.util.EnumSet;
import java.util.Set;

import com.trtr.process.geo.RockType.RockClass;
import org.junit.jupiter.api.Test;

/** docs/015 岩石：岩性省的尺度、种类和确定性。 */
class LithologyTest {
    private static final long SEED = 20241229L;

    @Test
    void sameSeedGivesSameRockAndDifferentSeedsDiffer() {
        Lithology a = new Lithology(SEED);
        Lithology b = new Lithology(SEED);
        Lithology other = new Lithology(SEED + 1);
        int differing = 0;
        for (int i = 0; i < 400; i++) {
            int x = i * 97 - 15000;
            int z = i * 61 + 3000;
            assertEquals(a.rockAt(x, 40, z), b.rockAt(x, 40, z));
            if (a.rockAt(x, 40, z) != other.rockAt(x, 40, z)) differing++;
        }
        assertTrue(differing > 200, "another seed is another world: " + differing);
    }

    @Test
    void provincesAreRegionScale() {
        Lithology lithology = new Lithology(SEED);
        int changes = 0;
        int length = 60_000;
        long previous = lithology.provinceAt(-30_000, 777).id();
        for (int x = -30_000 + 4; x < 30_000; x += 4) {
            long id = lithology.provinceAt(x, 777).id();
            if (id != previous) changes++;
            previous = id;
        }
        double meanRun = (double) length / (changes + 1);
        assertTrue(meanRun >= 250 && meanRun <= 650, "mean province chord " + meanRun + " blocks, design 300-600");
    }

    @Test
    void plutonsAreMassiveAndSedimentsAreBedded() {
        Lithology lithology = new Lithology(SEED);
        boolean sawPluton = false;
        boolean sawBeds = false;
        for (int x = -20_000; x < 20_000 && !(sawPluton && sawBeds); x += 211) {
            Lithology.Column column = lithology.column(x, x / 3);
            Set<RockType> rocks = EnumSet.noneOf(RockType.class);
            for (int y = -20; y < 160; y++) rocks.add(column.rockAt(y));
            if (column.province().rockClass() == RockClass.PLUTONIC) {
                assertEquals(1, rocks.size(), "a pluton is one rock top to bottom");
                sawPluton = true;
            }
            if (column.province().rockClass() == RockClass.CLASTIC) {
                assertTrue(rocks.size() >= 2, "clastic sediments alternate with depth: " + rocks);
                for (RockType rock : rocks) assertEquals(RockClass.CLASTIC, rock.rockClass());
                sawBeds = true;
            }
        }
        assertTrue(sawPluton && sawBeds);
    }

    @Test
    void strataAreContinuousSideways() {
        Lithology lithology = new Lithology(SEED);
        int same = 0;
        int total = 0;
        for (int x = 0; x < 4000; x += 3) {
            for (int y = 20; y < 60; y += 13) {
                total++;
                if (lithology.rockAt(x, y, 500) == lithology.rockAt(x + 1, y, 500)) same++;
            }
        }
        assertTrue(same > total * 0.93, "neighbouring columns share a bed: " + same + "/" + total);
    }
}
