package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

import static com.trtr.chem.LeadSilverSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 铅银锌汞（docs/013 M3d 与 M3 支线）：金属和硫一路对得上账。空气里的氧、湿气不入账，烧掉的炭也不入账。 */
class LeadSilverRulesTest {
    private static final Element[] AIR = {Element.O, Element.H, Element.C};

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    @Test
    void kilnPanAndRetortLoseNoMetalAndNoSulfur() {
        for (OreType type : new OreType[] {OreType.GALENA, OreType.SMITHSONITE, OreType.CINNABAR, OreType.PYRITE}) {
            Mixture ore = type.composition(Ores.Grade.MEDIUM);
            for (double kelvin : new double[] {600, 900, 1000, 1250}) {
                String message = type + " at " + kelvin + " K";
                LeadSmelting.Roast roast = LeadSmelting.roast(ore, kelvin);
                Atoms.assertConserved(Atoms.of(ore), Atoms.of(roast.solids())
                        .add(TRTRSubstances.SULFUR_DIOXIDE, roast.sulfurDioxide()).add(MERCURY, roast.mercury()), "kiln, " + message, AIR);
                Mixture charge = ore.plus(TRTRSubstances.CARBON, 10);
                RetortRules.Result retort = RetortRules.step(charge, kelvin);
                Atoms.assertConserved(Atoms.of(charge), Atoms.of(retort.residue(), retort.condensate(), retort.lost()), "retort, " + message, AIR);
            }
        }
        Mixture contents = OreType.GALENA.composition(Ores.Grade.MEDIUM).plus(TRTRSubstances.CARBON, 10);
        Atoms before = Atoms.of(contents);
        Atoms after = new Atoms();
        for (int second = 0; second < 60; second++) {
            LeadSmelting.PanStep step = LeadSmelting.panStep(contents, 900);
            contents = step.contents();
            after.add(step.gases());
        }
        Atoms.assertConserved(before, after.add(contents), "pan", AIR);
        assertEquals(before.get(Element.PB), contents.amountOf(LEAD), 1e-6, "with charcoal enough all the lead is won");
    }

    @Test
    void cupellationLeavesTheSilverAndAccountsForTheLead() {
        Mixture metal = mix(LEAD, 10, SILVER, 0.025);
        double absorbed = 0;
        double fume = 0;
        for (int second = 0; second < 100 && !Cupellation.finished(metal); second++) {
            Cupellation.Step step = Cupellation.step(metal, 1200, true, Cupellation.CUPEL_CAPACITY_MOL - absorbed);
            metal = step.metal();
            absorbed += step.absorbed();
            fume += step.fume();
        }
        assertTrue(Cupellation.finished(metal));
        assertEquals(0.025, metal.amountOf(SILVER), 1e-9);
        assertEquals(10, metal.amountOf(LEAD) + absorbed + fume, 1e-9, "no lead is created or lost");
        assertTrue(fume > 0 && absorbed > fume);
    }

    @Test
    void cementationBrassIsCappedHoweverOftenItIsFired() {
        Mixture charge = mix(TRTRSubstances.COPPER, 10, SMITHSONITE, 6, TRTRSubstances.CARBON, 10);
        for (int firing = 0; firing < 3; firing++) {
            Cementation.Result fired = Cementation.fire(charge, 1250);
            assertEquals(Cementation.MAX_ZINC_PERCENT, Cementation.zincPercent(fired.metal()), 1e-6);
            Atoms.assertConserved(Atoms.of(charge), Atoms.of(fired.contents()).add(ZINC, fired.zincLost()), "cementation", AIR);
            charge = fired.metal().plus(SMITHSONITE, 6).plus(TRTRSubstances.CARBON, 10);
        }
    }

    /** 硫化矿堆风化到尽头：铁、铜都成了矾，硫在矾和流走的酸里。 */
    @Test
    void weatheringEndsWithEveryAtomInTheVitriolOrTheRunOff() {
        for (boolean raining : new boolean[] {false, true}) {
            Mixture ore = OreType.PYRITE.composition(Ores.Grade.MEDIUM).plus(CHALCOPYRITE, 6);
            Atoms before = Atoms.of(ore);
            Atoms after = new Atoms();
            for (int tick = 0; tick < 400; tick++) {
                Weathering.Step step = Weathering.step(ore, raining);
                ore = step.ore();
                after.add(step.salts()).add(com.trtr.chem.FluidSubstances.SULFURIC_ACID, step.acidRunoff());
            }
            assertTrue(!Weathering.weatherable(ore));
            Atoms.assertConserved(before, after.add(ore), "weathering", AIR);
        }
    }
}
