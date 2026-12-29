package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

class OreAndKilnTest {

    @Test
    void washingKeepsHeavyMineralsAndShedsQuartz() {
        Mixture washed = OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
        assertEquals(4.75, washed.amountOf(TRTRSubstances.MALACHITE), 1e-9);
        assertEquals(1.8, washed.amountOf(TRTRSubstances.SILICA), 1e-9);
        assertEquals(0.38, washed.amountOf(TRTRSubstances.HEMATITE), 1e-9, "hematite is heavier than malachite and stays");
    }

    @Test
    void richerOreCarriesMoreCopperAndLessGangue() {
        double poor = Ores.malachite(Ores.Grade.POOR).purityOf(TRTRSubstances.MALACHITE);
        double medium = Ores.malachite(Ores.Grade.MEDIUM).purityOf(TRTRSubstances.MALACHITE);
        double rich = Ores.malachite(Ores.Grade.RICH).purityOf(TRTRSubstances.MALACHITE);
        assertTrue(poor < medium && medium < rich);
    }

    @Test
    void ceramicStagesFollowKilnTemperature() {
        assertEquals(KilnRules.CeramicStage.RAW, KilnRules.ceramicStage(1049));
        assertEquals(KilnRules.CeramicStage.EARTHENWARE, KilnRules.ceramicStage(1050));
        assertEquals(KilnRules.CeramicStage.EARTHENWARE, KilnRules.ceramicStage(1249));
        assertEquals(KilnRules.CeramicStage.STONEWARE, KilnRules.ceramicStage(1250));
    }

    @Test
    void roastingTurnsSulfidesIntoOxides() {
        Mixture cold = KilnRules.fire(Ores.chalcocite(), 899);
        assertTrue(KilnRules.sameComposition(cold, Ores.chalcocite()), "below 900 K nothing happens");
        Mixture roasted = KilnRules.fire(Ores.chalcocite(), 1000);
        assertEquals(8, roasted.amountOf(TRTRSubstances.COPPER_OXIDE), 1e-9);
        assertEquals(0.75, roasted.amountOf(TRTRSubstances.HEMATITE), 1e-9);
        assertFalse(roasted.contains(TRTRSubstances.CHALCOCITE));
        assertFalse(roasted.contains(TRTRSubstances.TROILITE));
        assertFalse(roasted.contains(TRTRSubstances.SULFUR_DIOXIDE), "gases leave the kiln");
        assertFalse(roasted.contains(TRTRSubstances.OXYGEN));
    }

    @Test
    void malachiteCalcinesWellBelowBrickTemperature() {
        Mixture fired = KilnRules.fire(Ores.malachite(Ores.Grade.RICH), 700);
        assertEquals(14, fired.amountOf(TRTRSubstances.COPPER_OXIDE), 1e-9);
        assertFalse(fired.contains(TRTRSubstances.MALACHITE));
        assertTrue(KilnRules.sameComposition(fired, KilnRules.fire(fired, 1300)), "a second firing changes nothing");
    }
}
