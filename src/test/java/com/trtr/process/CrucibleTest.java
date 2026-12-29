package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** docs/012 坩埚炉：配炭、吹炼、渣与损失。这些断言就是文档里的参考值。 */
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
    void nothingHappensBelowReductionTemperature() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(999, false);
        assertFalse(crucible.contents().contains(TRTRSubstances.COPPER));
        assertTrue(crucible.contents().contains(TRTRSubstances.COPPER_OXIDE), "malachite has already calcined");
        assertFalse(crucible.molten(999));
    }

    @Test
    void twoConcentratesPerCharcoalGivesFullYieldWithALittleIron() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(HOT, false);
        Mixture metal = crucible.metal();
        assertEquals(19.0, metal.amountOf(TRTRSubstances.COPPER), 1e-6, "all copper is reduced");
        assertEquals(0, crucible.carbon(), 1e-6);
        double iron = MaterialProperties.atomPercent(metal, Element.FE);
        assertTrue(iron > 3.0 && iron < 4.0, "the half mole of spare carbon pulls in iron: " + iron);
        assertFalse(MaterialProperties.isIngotGrade(metal));
        assertTrue(crucible.molten(HOT));
        assertTrue(crucible.canPour(HOT, 10));
    }

    @Test
    void blowingRemovesIronBeforeCopper() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(HOT, false);
        int seconds = 0;
        while (!MaterialProperties.isIngotGrade(crucible.metal()) && seconds < 60) {
            crucible.step(HOT, true);
            seconds++;
        }
        assertTrue(seconds >= 2 && seconds <= 6, "a few seconds of air is enough: " + seconds);
        assertTrue(crucible.metal().amountOf(TRTRSubstances.COPPER) > 18.9, "copper is untouched while iron remains");
        assertFalse(crucible.contents().contains(TRTRSubstances.CUPROUS_OXIDE));
    }

    @Test
    void overblowingBurnsCopperAndCharcoalBringsItBack() {
        Crucible crucible = charged(concentrate(), 2, 1);
        crucible.step(HOT, false);
        for (int i = 0; i < 20; i++) {
            crucible.step(HOT, true);
        }
        double lost = 19.0 - crucible.metal().amountOf(TRTRSubstances.COPPER);
        assertTrue(lost > 5, "overblown copper turns to red oxide: " + lost);
        assertTrue(crucible.contents().contains(TRTRSubstances.CUPROUS_OXIDE));
        crucible.add(charcoal(1));
        crucible.step(HOT, false);
        assertEquals(19.0, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-6);
    }

    @Test
    void shortCarbonGivesPureCopperButLeavesOxideInTheSlag() {
        Crucible crucible = charged(concentrate(), 5, 2);
        crucible.step(HOT, false);
        assertEquals(40.0, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-6);
        assertEquals(7.5, crucible.slag().amountOf(TRTRSubstances.COPPER_OXIDE), 1e-6);
        assertTrue(MaterialProperties.isIngotGrade(crucible.metal()), "iron stays in the slag");
        assertEquals(0, MaterialProperties.atomPercent(crucible.metal(), Element.FE), 1e-9);
    }

    @Test
    void slagIsRechargeable() {
        Crucible first = charged(concentrate(), 5, 2);
        first.step(HOT, false);
        Mixture slag = first.skim();
        assertEquals(0, first.slag().totalMoles(), 1e-9);
        Crucible second = new Crucible();
        second.add(slag);
        second.add(charcoal(1));
        second.step(HOT, false);
        assertTrue(second.metal().amountOf(TRTRSubstances.COPPER) > 7.5, "oxide and trapped metal are both recovered");
    }

    @Test
    void unwashedOreLosesFarMoreCopperToSlag() {
        Crucible washed = charged(concentrate(), 2, 1);
        Crucible unwashed = charged(Ores.malachite(Ores.Grade.MEDIUM), 2, 1);
        washed.step(HOT, false);
        unwashed.step(HOT, false);
        double washedLoss = washed.trapped() / washed.metal().totalMoles();
        double unwashedLoss = unwashed.trapped() / unwashed.metal().totalMoles();
        assertTrue(washedLoss < 0.03, "washed: " + washedLoss);
        assertTrue(unwashedLoss > 0.10, "unwashed: " + unwashedLoss);
        assertTrue(unwashed.contents().totalMoles() > 1.8 * washed.contents().totalMoles(), "and it fills the crucible");
    }

    @Test
    void unroastedSulfideMakesSulfurousMetal() {
        Crucible crucible = charged(Ores.chalcocite(), 1, 1);
        crucible.step(HOT, false);
        assertTrue(MaterialProperties.atomPercent(crucible.metal(), Element.S) > 20, "matte, not copper");
        Crucible roasted = charged(KilnRules.fire(Ores.chalcocite(), 1000), 1, 1);
        roasted.step(HOT, false);
        assertEquals(0, MaterialProperties.atomPercent(roasted.metal(), Element.S), 1e-9);
        assertEquals(8, roasted.metal().amountOf(TRTRSubstances.COPPER), 1e-6);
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
        assertEquals(MaterialProperties.atomPercent(ingot, Element.FE),
                MaterialProperties.atomPercent(crucible.metal(), Element.FE), 1e-6);
    }

    @Test
    void capacityIsEnforced() {
        Crucible crucible = new Crucible();
        assertTrue(crucible.add(Mixture.of(293, TRTRSubstances.COPPER, 160)));
        assertFalse(crucible.add(charcoal(1)));
        assertEquals(160, crucible.dump().totalMoles(), 1e-9);
        assertTrue(crucible.isEmpty());
    }
}
