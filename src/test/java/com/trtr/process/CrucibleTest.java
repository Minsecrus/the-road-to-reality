package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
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

    @Test
    void pouringTakesMetalInProportionAndRespectsEntrainment() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(HOT, false);
        double pourable = crucible.pourable();
        assertFalse(crucible.canPour(HOT, pourable + 0.5));
        assertFalse(crucible.canPour(1300, 10), "not molten");
        Mixture ingot = crucible.pour(10);
        assertEquals(10, ingot.totalMoles(), 1e-9);
        assertEquals(pourable - 10, crucible.pourable(), 1e-6);
        assertEquals(MaterialProperties.weightPercent(ingot, Element.FE),
                MaterialProperties.weightPercent(crucible.metal(), Element.FE), 1e-6);
    }
}
