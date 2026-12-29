package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** docs/012 柴堆参考值表：敞开面数 0/1/2 → 木炭 3/1/0。 */
class CharcoalHeapTest {

    @Test
    void sealedHeapYieldsThreePieces() {
        assertEquals(3, CharcoalHeap.simulate(0));
    }

    @Test
    void everyOpenFaceCostsCharcoal() {
        assertEquals(1, CharcoalHeap.simulate(1));
        assertEquals(0, CharcoalHeap.simulate(2));
        assertEquals(0, CharcoalHeap.simulate(6));
    }

    @Test
    void sealingLateOnlyCostsTheOpenSteps() {
        Mixture heap = CharcoalHeap.fresh();
        heap = CharcoalHeap.burnStep(heap, 5); // one step fully exposed before the player finishes covering
        for (int step = 1; step < CharcoalHeap.STEPS; step++) {
            heap = CharcoalHeap.burnStep(heap, 0);
        }
        Mixture done = CharcoalHeap.finish(heap);
        assertEquals(48 - 8 * 2.25 - 5 * 1.5, done.amountOf(TRTRSubstances.CARBON), 1e-6);
        assertEquals(2, CharcoalHeap.charcoalPieces(done));
    }

    @Test
    void oxygenBurnsOneCarbonWhetherWoodOrChar() {
        Mixture charred = CharcoalHeap.finish(CharcoalHeap.fresh());
        assertEquals(48, charred.amountOf(TRTRSubstances.CARBON), 1e-9);
        Mixture burnt = CharcoalHeap.burnStep(charred, 0);
        assertEquals(48 - 2.25, burnt.amountOf(TRTRSubstances.CARBON), 1e-9);
    }
}
