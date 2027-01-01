package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 坩埚炉（docs/012）：吹过头的铜能还原回来，渣可以回炉，浇铸按比例取金属。 */
class CrucibleTest {
    private static final double HOT = 1500;

    private static Mixture charcoal(int pieces) {
        return Mixture.of(293, TRTRSubstances.CARBON, 10.0 * pieces);
    }

    private static Crucible charged(Mixture ore, int oreCount, int charcoalPieces) {
        Crucible crucible = new Crucible();
        for (int i = 0; i < oreCount; i++) {
            assertTrue(crucible.add(ore));
        }
        assertTrue(crucible.add(charcoal(charcoalPieces)));
        return crucible;
    }

    private static Mixture concentrate() {
        return OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
    }

    @Test
    void overblowingBurnsCopperAndCharcoalBringsItBack() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(HOT, false);
        double copper = crucible.metal().amountOf(TRTRSubstances.COPPER);
        for (int i = 0; i < 20; i++) {
            crucible.step(HOT, true);
        }
        double lost = copper - crucible.metal().amountOf(TRTRSubstances.COPPER);
        assertTrue(lost > 5, "overblown copper turns to red oxide: " + lost);
        assertTrue(crucible.contents().contains(TRTRSubstances.CUPROUS_OXIDE));
        crucible.add(charcoal(1));
        crucible.step(HOT, false);
        assertEquals(copper, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-6);
    }

    @Test
    void slagIsRechargeable() {
        Crucible first = charged(concentrate(), 5, 2);
        first.step(HOT, false);
        Mixture slag = first.skim();
        double inSlag = Atoms.of(slag).get(Element.CU);
        assertEquals(5 * Atoms.of(concentrate()).get(Element.CU), Atoms.of(first.contents()).get(Element.CU) + inSlag, 1e-9);
        assertEquals(0, first.slag().totalMoles(), 1e-9);
        Crucible second = new Crucible();
        second.add(slag);
        second.add(charcoal(1));
        second.step(HOT, false);
        assertEquals(inSlag, second.metal().amountOf(TRTRSubstances.COPPER), 1e-9, "oxide and trapped metal are both recovered");
    }

    /** 浇铸：一锅浇出来的锭一个成分，杂质在档上；锭加锅里剩的等于浇之前的，一个原子也不差。 */
    @Test
    void oneHeatGivesOneKindOfIngotAndNothingIsLost() {
        Crucible crucible = charged(concentrate(), 10, 5);
        crucible.step(HOT, false);
        crucible.skim();
        crucible.setContents(crucible.contents().plus(TRTRSubstances.IRON, 0.8137).plus(TRTRSubstances.TIN, 0.0123));
        assertFalse(crucible.canPour(HOT, crucible.pourable() + 0.5));
        assertFalse(crucible.canPour(1300, 10), "not molten");
        Mixture before = crucible.contents();
        Mixture poured = Mixture.empty(293);
        Mixture first = null;
        int alike = 0, ingots = 0;
        for (; crucible.canPour(HOT, 10); ingots++) {
            Mixture ingot = crucible.pour(10);
            assertEquals(10, ingot.totalMoles(), 1e-9);
            if (first == null) first = ingot;
            if (Math.abs(ingot.amountOf(TRTRSubstances.IRON) - first.amountOf(TRTRSubstances.IRON)) < 1e-9) alike++;
            poured = poured.plusAll(ingot);
        }
        assertTrue(ingots >= 4 && alike >= ingots - 1, alike + " of " + ingots + " alike");
        assertEquals(before.weightPercent(Element.FE), first.weightPercent(Element.FE), 0.01, "what was put in on purpose is poured as it is");
        double tin = before.weightPercent(Element.SN);
        assertTrue(first.weightPercent(Element.SN) <= 1.01 * tin && first.weightPercent(Element.SN) > 0.75 * tin, "a trace is poured at the grade next below it");
        Mixture all = poured.plusAll(crucible.contents());
        for (Element element : new Element[] {Element.CU, Element.FE, Element.SN}) {
            assertEquals(Atoms.of(before).get(element), Atoms.of(all).get(element), 1e-9, element.symbol());
        }
    }

    /** 只装矿、装到装不下，再烧黑：还原用的木炭照样进得去，炼得出铜。 */
    @Test
    void aPotFilledWithOreStillTakesItsCharcoal() {
        for (Mixture ore : new Mixture[] {concentrate(), Ores.malachite(Ores.Grade.MEDIUM), Ores.malachite(Ores.Grade.RICH)}) {
            Crucible crucible = new Crucible();
            while (crucible.add(ore)) { }
            crucible.step(HOT, false); // malachite turns to twice its moles of oxide
            assertFalse(crucible.add(ore), "the room left is for charcoal, not for more ore");
            double copper = Atoms.of(crucible.contents()).get(Element.CU);
            int pieces = 0;
            while (crucible.metal().amountOf(TRTRSubstances.COPPER) < copper - 1e-6) {
                assertTrue(crucible.add(charcoal(1)), "charcoal piece " + (pieces + 1) + " refused at " + crucible.contents().totalMoles() + " mol");
                crucible.step(HOT, false);
                pieces++;
            }
            assertTrue(crucible.molten(HOT) && crucible.pourable() > 10);
        }
    }

    /** 没化开就铲出来：每一块都装得回空坩埚，配上炭又炼得出铜。从前整锅一块的也装得回去。 */
    @Test
    void whatIsDugOutGoesBackIn() {
        Crucible crucible = new Crucible();
        while (crucible.add(concentrate())) { }
        crucible.step(HOT, false);
        Mixture all = crucible.dump();
        int lumps = Crucible.lumps(all);
        for (Mixture piece : new Mixture[] {all.scaled(1.0 / lumps), all.scaled(2)}) {
            Crucible again = new Crucible();
            assertTrue(again.add(piece));
            while (Crucible.reductantRoom(again.contents()) > 0) assertTrue(again.add(charcoal(1)));
            again.step(HOT, false);
            assertEquals(Atoms.of(piece).get(Element.CU), again.metal().amountOf(TRTRSubstances.COPPER), 1e-6);
        }
    }

    /** wiki 写的一炉：十份中品位精矿加五块木炭。 */
    @Test
    void theBatchInTheGuideFits() {
        charged(concentrate(), 10, 5);
    }
}
