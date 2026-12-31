package com.trtr.process.geo;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** docs/015 岩石：同一种子同一世界。 */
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
}
