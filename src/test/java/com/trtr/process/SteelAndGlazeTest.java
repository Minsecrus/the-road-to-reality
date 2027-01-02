package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Element;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.process.ClayBody.Clay;
import com.trtr.process.ClayBody.Temper;
import com.trtr.process.ClayBody.Wall;
import com.trtr.process.Fusing.Fit;
import com.trtr.process.GlassRules.GlassType;
import com.trtr.process.LimeRules.Glaze;
import com.trtr.process.SteelCasting.Strand;
import org.junit.jupiter.api.Test;

/** 釉、搪瓷、封接是同一条规律（docs/012 釉）；钢水怎么凝住、连铸拉多快（docs/014 钢锭与连铸）。 */
class SteelAndGlazeTest {
    private static ClayBody body(Clay clay, Temper temper, int percent) {
        return new ClayBody(clay, temper, percent, Wall.COILED);
    }

    @Test
    void glassIsStrongSqueezedAndWeakStretched() {
        // the handbook figures: soda-lime 9.0, lead 8.9, potash 9.4, and a borosilicate that suits tungsten
        assertEquals(9.0, Fusing.glass(GlassType.SODA_LIME), 0.5);
        assertEquals(9.0, Fusing.glass(GlassType.LEAD), 0.7);
        assertEquals(9.4, Fusing.glass(GlassType.POTASH_LIME), 0.5);
        double hard = Fusing.glass(GlassType.BOROSILICATE);
        assertTrue(hard < 5.5 && Fusing.seals(hard, MaterialProperties.expansion(Element.W)) && !Fusing.seals(hard, MaterialProperties.expansion(Element.PT)), "borosilicate " + hard);

        for (Glaze glaze : Glaze.values()) {
            assertEquals(Fit.SOUND, Fusing.glaze(glaze, ClayBody.USUAL), glaze + " on the usual clay");
            assertEquals(Fit.CRAZED, Fusing.glaze(glaze, body(Clay.RIVER, Temper.GROG, 44)), glaze + " on grog, which shrinks too little");
        }
        assertEquals(Fit.CRAZED, Fusing.glaze(Glaze.ASH, body(Clay.RIVER, Temper.SAND, 11)), "rich clay crazes an ash glaze");
        assertEquals(Fit.SOUND, Fusing.glaze(Glaze.ASH, body(Clay.RIVER, Temper.FLINT, 25)), "flint cures it, as every potter knows");
        assertEquals(Fit.FLAKED, Fusing.glaze(Glaze.ASH, body(Clay.RIVER, Temper.FLINT, 44)), "and too much flint throws the glaze off");

        double iron = MaterialProperties.expansion(Element.FE);
        assertEquals(Fit.SOUND, Fusing.coat(Fusing.glass(GlassType.SODA_LIME), iron), "window glass is enamel for iron");
        assertEquals(Fit.FLAKED, Fusing.coat(hard, iron), "laboratory glass is not");
    }

    @Test
    void scrapLeavesItsCopperAndLosesItsChromium() {
        Mixture clean = Steelmaking.pig(1000, 0.3, 0.1, 0.4, 0);
        double copper = clean.totalMass() * 0.006 / Element.CU.atomicMass(), tin = clean.totalMass() * 0.001 / Element.SN.atomicMass();
        Mixture coppery = clean.plus(com.trtr.chem.TRTRSubstances.COPPER, copper), tinned = clean.plus(com.trtr.chem.TRTRSubstances.TIN, tin);
        assertEquals(0, Residuals.redShort(clean));
        assertTrue(Residuals.redShort(coppery) > 0.1 && Residuals.redShort(tinned) > 0.1, "six parts of copper in a thousand, or one of tin, and it cracks in the rolls");
        double nickel = clean.totalMass() * 0.004 / Element.NI.atomicMass();
        assertEquals(0, Residuals.redShort(coppery.plus(com.trtr.chem.TRTRSubstances.byId("nickel"), nickel)), "nickel holds the copper in solution");
        assertEquals(0, Residuals.redShort(coppery.plusAll(clean)), "and as much clean iron again thins it out");

        Mixture bath = coppery.plus(com.trtr.chem.ElectricSubstances.CHROMIUM, 20).plus(com.trtr.chem.TRTRSubstances.byId("nickel"), 10);
        Mixture done = bath.plus(com.trtr.chem.TRTRSubstances.CALCIUM_OXIDE, 100);
        for (int second = 0; second < 1200; second++) done = Steelmaking.openHearthSecond(done, com.trtr.multiblock.Cell.Lining.BASIC);
        assertTrue(done.amountOf(com.trtr.chem.ElectricSubstances.CHROMIUM) < 15 && Math.abs(2 * done.amountOf(com.trtr.chem.SynthesisSubstances.CHROMIA) + done.amountOf(com.trtr.chem.ElectricSubstances.CHROMIUM) - 20) < 1e-6,
                "the open hearth burns the chromium into the slag: " + done.amountOf(com.trtr.chem.ElectricSubstances.CHROMIUM));
        assertTrue(Math.abs(done.amountOf(com.trtr.chem.TRTRSubstances.COPPER) - copper) < 1e-9 && Math.abs(done.amountOf(com.trtr.chem.TRTRSubstances.byId("nickel")) - 10) < 1e-9, "and leaves copper and nickel where they are");

        Mixture blown = bath;
        for (int second = 0; second < 200; second++) blown = Steelmaking.blowSecond(blown, com.trtr.multiblock.Cell.Lining.ACIDIC, Steelmaking.blowOxygen(blown, 1));
        assertTrue(blown.amountOf(com.trtr.chem.ElectricSubstances.CHROMIUM) < 1e-6 && Math.abs(blown.amountOf(com.trtr.chem.TRTRSubstances.COPPER) - copper) < 1e-9, "and so does the converter");

        assertEquals(Residuals.Stream.BURSTING, Residuals.stream(Steelmaking.pig(10, 1, 0.1, 0.3, 0)));
        assertEquals(Residuals.Stream.CAST, Residuals.stream(Steelmaking.pig(10, 3.5, 2, 0.3, 0)));
        assertEquals(Residuals.Stream.NONE, Residuals.stream(Mixture.of(300, com.trtr.chem.TRTRSubstances.COPPER, 10)));
        assertTrue(Residuals.Sign.CHROMIUM.in(bath) && Residuals.stream(coppery) == Residuals.stream(clean), "copper does not show in the sparks");
        assertTrue(Residuals.pull(clean) == Residuals.Pull.STRONG && Residuals.pull(Mixture.of(300, com.trtr.chem.TRTRSubstances.COPPER, 10)) == Residuals.Pull.NONE
                && Residuals.pull(Steelmaking.pig(10, 1.2, 0.2, 13, 0)) == Residuals.Pull.NONE, "nor does a magnet take manganese steel");
        assertTrue(SteelCasting.heads(clean, 100, true) == 8 && SteelCasting.heads(clean, 100) == 18, "a hot top saves ten bars in a hundred");
    }

    @Test
    void anIngotLosesItsHeadAndAStrandOnlyItsEnds() {
        Mixture quiet = Steelmaking.pig(1000, 0.2, 0.3, 0.5, 0), blown = Steelmaking.pig(1000, 0.1, 0, 0, 0).plus(IronworksChemistry.WUSTITE, 8);
        assertEquals(0, SteelCasting.boil(quiet));
        assertTrue(SteelCasting.boil(blown) == 1 && SteelCasting.heads(blown, 100) == 5 && SteelCasting.heads(quiet, 100) == 18 && SteelCasting.heads(quiet, 1) == 1);
        assertTrue(SteelCasting.worked(SteelCasting.body(blown), 0.1).equals(Flaw.NONE) && SteelCasting.worked(SteelCasting.body(blown), 0.8).gas() > 10, "mild steel welds up in the rolls");
        assertEquals(SteelCasting.head(), SteelCasting.worked(SteelCasting.head(), 0.1), "a pipe never does");
        Mixture[] killed = SteelCasting.deoxidised(blown.plus(IronworksChemistry.SILICON, 10));
        assertTrue(killed[0].amountOf(IronworksChemistry.WUSTITE) == 0 && SteelCasting.boil(killed[0]) == 0
                && Math.abs(killed[0].plusAll(killed[1]).totalMass() - blown.plus(IronworksChemistry.SILICON, 10).totalMass()) < 1e-6);

        double two = SteelCasting.fastest(2, 80, 1), six = SteelCasting.fastest(6, 80, 1), many = SteelCasting.fastest(40, 80, 1);
        assertTrue(two > 0.08 && six > 2 * two && many > six && many == SteelCasting.fastest(80, 80, 1), "more rolls, more speed, till the mould is the limit: " + two + " " + six + " " + many);
        assertTrue(SteelCasting.fastest(2, 20, 1) > two && SteelCasting.fastest(2, 80, 0.5) < two, "cooler steel and more water go faster");
        assertEquals(Strand.SOUND, SteelCasting.strand(2, 0.95 * two, 80, 1, 0));
        assertEquals(Strand.LIQUID, SteelCasting.strand(2, 1.1 * two, 80, 1, 0));
        assertEquals(Strand.THIN, SteelCasting.strand(40, 1.1 * many, 80, 1, 0));
        assertEquals(Strand.THIN, SteelCasting.strand(8, 0.25, 80, 1, 1), "steel that still boils leaks");
        assertTrue(SteelCasting.fastest(2, 120, 1) > SteelCasting.SPEEDS[SteelCasting.NEW_SPEED], "as it is set when new, two lengths hold whatever a converter pours");
        double barsPerSecond = two * SteelCasting.IRON_PER_METRE / 10, seconds = 95 / Thermite.ladleCooling(1000);
        assertTrue(barsPerSecond > 1 && barsPerSecond < 2 && barsPerSecond * seconds > 60 && barsPerSecond * seconds < 120, "two lengths of roll just about empty a converter's ladle before it freezes: " + barsPerSecond * seconds);
        assertFalse(SteelCasting.centre(30).voids() > 0);
        assertTrue(SteelCasting.centre(100).voids() > Soundness.SOUND);
        int soft = DieForging.DIE_LIFE / DieForging.wear(3, 1400, 4.5), hardened = DieForging.DIE_LIFE / DieForging.wear(3, 1400, 6.5);
        assertTrue(soft > 10 && soft < 60 && hardened > 3 * soft && DieForging.joules(3, 1400) / DieForging.WATTS < 60, "a soft die lasts " + soft + ", a hard one " + hardened);
    }
}
