package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Heat;
import com.trtr.process.SensoryCues.Glow;
import com.trtr.process.SensoryCues.Smoke;
import org.junit.jupiter.api.Test;

/** docs/022 二：火色表、烟的颜色、柴堆看烟。 */
class SensoryCuesTest {
    @Test
    void fireColourTableGivesLightLevels() {
        double[] kelvin = {293, 799, 800, 999, 1000, 1149, 1150, 1299, 1300, 1449, 1450, 1649, 1650, 2000};
        int[] light = {0, 0, 4, 4, 7, 7, 10, 10, 12, 12, 14, 14, 15, 15};
        for (int index = 0; index < kelvin.length; index++) {
            assertEquals(light[index], SensoryCues.fireLight(kelvin[index]), "at " + kelvin[index] + " K");
        }
        assertEquals(Glow.DAZZLING_WHITE, Glow.of(1700));
    }

    @Test
    void glowTiersAgreeWithTheFurnaceFireColours() {
        for (double kelvin = 300; kelvin < 1650; kelvin += 13) {
            assertEquals(Heat.FireColor.of(kelvin).key(), Glow.of(kelvin).key(), "at " + kelvin + " K");
        }
    }

    @Test
    void charcoalHeapSmokeGoesWhiteYellowThenThinBlue() {
        Smoke[] expected = {Smoke.WHITE_LIGHT, Smoke.WHITE_LIGHT, Smoke.WHITE_LIGHT, Smoke.YELLOW, Smoke.YELLOW,
                Smoke.YELLOW, Smoke.THIN_BLUE, Smoke.THIN_BLUE, Smoke.THIN_BLUE};
        for (int step = 0; step <= CharcoalHeap.STEPS; step++) {
            assertEquals(expected[step], SensoryCues.heapSmoke(step, CharcoalHeap.STEPS), "after step " + step);
        }
        assertTrue(Smoke.THIN_BLUE.density() < Smoke.YELLOW.density() && Smoke.YELLOW.density() < Smoke.WHITE_LIGHT.density(),
                "The smoke thins as the charring finishes");
        assertEquals(SensoryCues.Sound.CRACKLE, SensoryCues.heapSound(0, CharcoalHeap.STEPS));
        assertNull(SensoryCues.heapSound(5, CharcoalHeap.STEPS));
    }

    @Test
    void poisonousSmokesHugTheGround() {
        assertTrue(Smoke.WHITE_HEAVY.heavy() && Smoke.YELLOW_GREEN.heavy());
        for (Smoke smoke : new Smoke[] {Smoke.WHITE_LIGHT, Smoke.GREY, Smoke.BLACK_DENSE, Smoke.YELLOW, Smoke.BROWN_RED}) {
            assertTrue(!smoke.heavy(), smoke + " rises");
        }
    }
}
