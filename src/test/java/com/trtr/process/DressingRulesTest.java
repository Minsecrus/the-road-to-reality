package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Dressing.Feed;
import com.trtr.process.Dressing.Split;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 选矿（docs/019 三）：每种矿、每台设备、每档粒度都不多出也不丢失一点料。 */
class DressingRulesTest {
    private static void assertSplit(Mixture ore, Split split, String message) {
        for (Mixture part : new Mixture[] {split.concentrate(), split.tailings(), split.lost()}) {
            part.asMap().values().forEach(amount -> assertTrue(amount >= 0, message));
        }
        for (Substance substance : ore.components()) {
            assertEquals(ore.amountOf(substance), split.total().amountOf(substance), 1e-9, message + " " + substance.id());
        }
    }

    @Test
    void everySeparationConservesItsFeed() {
        for (OreType type : OreType.values()) {
            Mixture ore = type.composition(Ores.Grade.MEDIUM);
            assertSplit(ore, Dressing.handPick(ore), type + " by hand");
            for (GrainSize grain : GrainSize.values()) {
                for (boolean tailings : new boolean[] {false, true}) {
                    Feed feed = new Feed(ore, grain, tailings);
                    for (Dressing.Gravity device : Dressing.Gravity.values()) {
                        assertSplit(ore, Dressing.gravity(feed, device), type + " " + grain + " " + device);
                        assertSplit(ore, Dressing.gravity(feed, device, Dressing.GALENA_SPHALERITE_CUT, 0.4), type + " " + grain + " " + device);
                    }
                    for (Dressing.Magnet device : Dressing.Magnet.values()) {
                        assertSplit(ore, Dressing.magnetic(feed, device), type + " " + grain + " " + device);
                    }
                    assertSplit(ore, Dressing.flotation(feed), type + " " + grain + " flotation");
                }
            }
        }
    }

    /** 焙烧只放出二氧化硫：金属和脉石都在焙砂里，硫一半在烟里、一半在焙砂里也要对得上。 */
    @Test
    void roastingLosesOnlySulfurDioxide() {
        for (OreType type : new OreType[] {OreType.GALENA, OreType.CHALCOPYRITE, OreType.PYRITE, OreType.CHALCOCITE}) {
            Mixture ore = type.composition(Ores.Grade.MEDIUM);
            for (double kelvin : new double[] {600, 800, 1000, 1150}) {
                assertRoast(ore, Roasting.fire(ore, kelvin), type + " at " + kelvin + " K");
            }
            assertRoast(ore, Roasting.heap(ore), type + " in a heap");
        }
        Mixture hematite = OreType.HEMATITE.composition(Ores.Grade.MEDIUM).plus(TRTRSubstances.CARBON, 1);
        Atoms.assertConserved(Atoms.of(hematite), Atoms.of(Roasting.magnetise(hematite, 800)), "magnetising roast", Element.O, Element.C, Element.H);
    }

    private static void assertRoast(Mixture ore, Roasting.Roast roast, String message) {
        Atoms after = Atoms.of(roast.solids()).add(TRTRSubstances.SULFUR_DIOXIDE, roast.sulfurDioxide());
        Atoms.assertConserved(Atoms.of(ore), after, message, Element.O, Element.C, Element.H);
    }
}
