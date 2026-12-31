package com.trtr.process;

import com.trtr.crafting.KnappingPattern;
import com.trtr.process.SoilRules.Applied;
import com.trtr.process.SoilRules.Fertilizer;
import com.trtr.process.SoilRules.Soil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** docs/020：打制形状敲得出来，土壤养分不溢出也不透支。 */
class LifeRulesTest {
    /** 只敲目标之外、已经露出边缘的格子，每种形状都要能从整块燧石敲到。 */
    @Test
    void everyKnappingShapeCanBeChippedFromTheEdge() {
        for (int shape : new int[] {KnappingPattern.BLADE, KnappingPattern.HAND_AXE, KnappingPattern.SPEAR_POINT,
                KnappingPattern.ARROWHEAD, KnappingPattern.SCRAPER}) {
            int mask = KnappingPattern.FULL;
            for (int pass = 0; pass < 25; pass++) {
                for (int cell = 0; cell < 25; cell++) {
                    if ((shape & (1 << cell)) == 0 && KnappingPattern.canChip(mask, cell)) mask &= ~(1 << cell);
                }
            }
            assertTrue(KnappingPattern.complete(mask, shape), "shape " + Integer.toBinaryString(shape));
            assertFalse(KnappingPattern.ruined(mask, shape));
        }
        assertFalse(KnappingPattern.canChip(KnappingPattern.FULL, 12), "not from the middle");
    }

    private static Soil soil(double nutrients, double ph) {
        return new Soil(nutrients, nutrients, nutrients, ph, 1, false, SoilRules.NOT_FALLOW);
    }

    @Test
    void soilOverflowsAtAHundredAndNeverGoesNegative() {
        Applied applied = SoilRules.apply(soil(80, 6.5), Fertilizer.SYNTHETIC_NITROGEN);
        double added = SoilRules.apply(soil(10, 6.5), Fertilizer.SYNTHETIC_NITROGEN).soil().n() - 10;
        assertEquals(100, applied.soil().n(), 1e-9);
        assertEquals(80 + added, applied.soil().n() + applied.overflowN(), 1e-9, "what the soil does not hold runs off");
        assertEquals(9, SoilRules.apply(soil(50, 8.8), Fertilizer.LIME).soil().ph(), 1e-9, "pH 4～9");
        assertEquals(0, SoilRules.harvest(soil(5, 6.5), CropNeeds.DEFAULT, 0).n(), 1e-9);
    }
}
