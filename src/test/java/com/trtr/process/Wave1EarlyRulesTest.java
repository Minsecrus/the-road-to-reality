package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** Step 2 Wave 1 纯规则测试：固定炭窑批量闷烧、独立坩埚 P16 等效性。 */
class Wave1EarlyRulesTest {
    @Test
    void brickCharcoalKilnBatchMatchesSingleSealedHeapAndLosesCharcoalWhenOpen() {
        int batches = 4;
        Mixture sealed = Mixture.of(CharcoalHeap.HEAP_TEMPERATURE_K, TRTRSubstances.CELLULOSE, CharcoalHeap.CELLULOSE_MOL * batches);
        Mixture open = sealed;
        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            sealed = CharcoalHeap.burnBatch(sealed, batches, 0);
            open = CharcoalHeap.burnBatch(open, batches, 2);
        }
        int sealedPieces = CharcoalHeap.charcoalPieces(CharcoalHeap.finish(sealed));
        int openPieces = CharcoalHeap.charcoalPieces(CharcoalHeap.finish(open));
        assertEquals(batches * CharcoalHeap.CHARCOAL_PER_LOG, sealedPieces, "Sealed 4-batch kiln yields 4x single sealed heap");
        assertTrue(openPieces < sealedPieces, "Open kiln door lets air burn away charcoal: " + openPieces + " vs " + sealedPieces);

        Mixture wet = Mixture.of(CharcoalHeap.HEAP_TEMPERATURE_K, TRTRSubstances.CELLULOSE, CharcoalHeap.CELLULOSE_MOL * batches);
        double waterKg = batches * 4 * WoodDrying.WATER_KG;
        while (waterKg > 1e-9) {
            double gone = Math.min(waterKg, batches * CharcoalHeap.DRIED_PER_STEP_KG);
            waterKg -= gone;
            wet = CharcoalHeap.driedOut(wet, gone);
        }
        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            wet = CharcoalHeap.burnBatch(wet, batches, 0);
        }
        int wetPieces = CharcoalHeap.charcoalPieces(CharcoalHeap.finish(wet));
        assertTrue(wetPieces < sealedPieces, "Wet wood burns cellulose driving off steam: " + wetPieces + " vs " + sealedPieces);
    }

    @Test
    void portableCrucibleHasIdenticalOutcomeUnderSameTemperatureAndAtmosphere() {
        Mixture charge = Ores.malachite(Ores.Grade.MEDIUM).scaled(2)
                .plus(TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL);
        Crucible furnacePot = new Crucible();
        Crucible kilnPot = new Crucible();
        assertTrue(furnacePot.add(charge));
        assertTrue(kilnPot.add(charge));

        double tempK = 1410; // above pure copper melting point (1358 K), reachable by a charcoal pottery kiln with 3-block chimney
        for (int s = 0; s < 30; s++) {
            furnacePot.step(tempK, false);
            furnacePot.second(tempK);
            kilnPot.step(tempK, false);
            kilnPot.second(tempK);
        }
        assertTrue(furnacePot.molten(tempK) && kilnPot.molten(tempK), "Both crucibles melt copper at 1410 K");
        assertEquals(furnacePot.pourable(), kilnPot.pourable(), 1e-9, "Identical physical conditions yield identical pourable copper");
        assertEquals(furnacePot.onceMolten(), kilnPot.onceMolten(), 1e-9, "Both record identical onceMolten state");

        // Cooling across a state save/restore counts thermal shock identically.
        Crucible.State carried = kilnPot.state(tempK);
        Crucible moved = new Crucible();
        moved.restore(carried);
        assertEquals(Crucible.HEATS, moved.heatsLeft());
        assertFalse(moved.second(Crucible.COLD_K - 20));
        assertEquals(Crucible.HEATS - 1, moved.heatsLeft());
        assertTrue(moved.frozen(Heat.AMBIENT_K), "Carried cooled crucible remembers its melt froze solid");
    }
}
