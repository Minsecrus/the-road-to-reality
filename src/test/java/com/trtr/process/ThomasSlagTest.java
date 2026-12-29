package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.multiblock.Cell;
import com.trtr.process.SoilRules.Fertilizer;
import com.trtr.process.SoilRules.Soil;
import org.junit.jupiter.api.Test;

/** 托马斯磷肥（docs/014、020）：磷从生铁到渣到田里的账。 */
class ThomasSlagTest {
    private static final Mixture THOMAS_PIG = Steelmaking.pig(1000, 3.8, 0.6, 1.0, 1.8);

    private static Mixture blow(Mixture bath, Cell.Lining lining) {
        Mixture out = bath;
        for (int second = 0; second < 400 && Steelmaking.phase(out, lining) != Steelmaking.Phase.END
                && Steelmaking.phase(out, lining) != Steelmaking.Phase.OVERBLOWN; second++) {
            out = Steelmaking.blowSecond(out, lining, Steelmaking.blowOxygen(out, 1));
        }
        return out;
    }

    @Test
    void aHundredIngotsOfThomasPigGiveSeventeenPiecesForFiftyTwoLime() {
        assertEquals(8.73, THOMAS_PIG.amountOf(IronworksChemistry.PHOSPHORUS), 0.05);
        assertEquals(52.4, ThomasSlag.limeNeeded(THOMAS_PIG), 0.3);
        assertEquals(17.5, ThomasSlag.phosphateFrom(THOMAS_PIG), 0.1);
        assertEquals(0, ThomasSlag.phosphateFrom(Steelmaking.standardPig(1000)), 1e-9, "no phosphorus, no phosphate");
    }

    @Test
    void theBlowPutsAllThePhosphorusIntoALimedBasicSlag() {
        Mixture limed = blow(THOMAS_PIG.plus(TRTRSubstances.CALCIUM_OXIDE, 100), Cell.Lining.BASIC);
        Mixture slag = Steelmaking.slag(limed);
        int pieces = Steelmaking.thomasPhosphate(slag);
        assertEquals(17, pieces);
        assertEquals((int) Math.floor(ThomasSlag.phosphateFrom(THOMAS_PIG)), pieces, "what the rule promises is what the slag holds");
        assertTrue(ThomasSlag.limeToSpare(limed));
        assertEquals(0, limed.amountOf(IronworksChemistry.PHOSPHORUS), 1e-6, "none left in the steel");
        // phosphorus is conserved: what left the iron is in the fertiliser (to within the piece that was rounded off)
        double inPig = 4 * THOMAS_PIG.amountOf(IronworksChemistry.PHOSPHORUS);
        assertEquals(inPig, ThomasSlag.phosphorusIn(pieces), 2.0);
        assertEquals(inPig, 2 * slag.amountOf(IronworksChemistry.TRICALCIUM_PHOSPHATE), 1e-6);
    }

    @Test
    void shortLimeLeavesPhosphorusInTheSteelAndAnAcidLiningHoldsNone() {
        Mixture shortLimed = blow(THOMAS_PIG.plus(TRTRSubstances.CALCIUM_OXIDE, 24), Cell.Lining.BASIC);
        assertEquals(8, Steelmaking.thomasPhosphate(Steelmaking.slag(shortLimed)), "24 mol of lime hold 4 mol of P4: 8 pieces");
        assertEquals(8, ThomasSlag.phosphateFrom(THOMAS_PIG, 24), 1e-9);
        assertTrue(shortLimed.amountOf(IronworksChemistry.PHOSPHORUS) > 4, "the rest stays in the steel");
        Mixture acid = blow(THOMAS_PIG.plus(TRTRSubstances.CALCIUM_OXIDE, 100), Cell.Lining.ACIDIC);
        assertEquals(0, Steelmaking.thomasPhosphate(Steelmaking.slag(acid)));
        Mixture unlimed = blow(THOMAS_PIG, Cell.Lining.BASIC);
        assertEquals(0, Steelmaking.thomasPhosphate(Steelmaking.slag(unlimed)), "a basic lining alone is not enough");
    }

    @Test
    void onePieceOnTheFieldIsThirtyFivePhosphorusAndALittleLime() {
        Soil poor = new Soil(60, 10, 60, 5.6, 1, false, SoilRules.NOT_FALLOW);
        Soil fed = SoilRules.apply(poor, Fertilizer.THOMAS_PHOSPHATE).soil();
        assertEquals(45, fed.p(), 1e-9);
        assertEquals(5.9, fed.ph(), 1e-9, "the free lime of the slag sweetens sour ground");
        assertEquals(poor.n(), fed.n(), 1e-9);
    }
}
