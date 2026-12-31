package com.trtr.semiconductor;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.Reaction;
import org.junit.jupiter.api.Test;

/** 看不出来就会错的几条：原子守恒，杂质在区熔和拉晶里不多不少，拉到一半存盘读回来照样往下长。 */
class SemiconductorRulesTest {
    @Test
    void reactionsConserveAtoms() {
        for (Reaction reaction : SemiconductorReactions.all()) {
            java.util.Map<com.trtr.chem.Element, Integer> balance = new java.util.EnumMap<>(com.trtr.chem.Element.class);
            reaction.reactants().forEach((substance, n) -> substance.formula().atoms().forEach((element, count) -> balance.merge(element, n * count, Integer::sum)));
            reaction.products().forEach((substance, n) -> substance.formula().atoms().forEach((element, count) -> balance.merge(element, -n * count, Integer::sum)));
            balance.values().forEach(left -> assertEquals(0, left, reaction.id()));
        }
    }

    @Test
    void refiningMovesImpuritiesAndLosesNone() {
        Crystal bar = Crystal.even(Semiconductor.GERMANIUM, Crystal.CRUDE_GERMANIUM, Crystal.LENGTH);
        Crystal rod = Crystal.even(Semiconductor.SILICON, Crystal.METALLURGICAL, Crystal.LENGTH);
        for (int i = 0; i < 10; i++) {
            bar = ZoneRefining.pass(bar, 0, new double[Dopant.values().length]);
            rod = ZoneRefining.pass(rod, 0, new double[Dopant.values().length]);
        }
        for (Dopant dopant : Dopant.values()) {
            assertEquals(Crystal.CRUDE_GERMANIUM.of(dopant), bar.mean().of(dopant), 0.02 * Crystal.CRUDE_GERMANIUM.of(dopant), "germanium " + dopant);
            assertEquals(Crystal.METALLURGICAL.of(dopant), rod.mean().of(dopant), 0.02 * Crystal.METALLURGICAL.of(dopant), "silicon " + dopant);
        }
        // The reason silicon needs the still: ten passes clean germanium of its arsenic, and hardly touch the boron in silicon.
        assertTrue(bar.cells().getFirst().of(Dopant.ARSENIC) < 1e-6 * Crystal.CRUDE_GERMANIUM.of(Dopant.ARSENIC));
        assertTrue(rod.cells().getFirst().of(Dopant.BORON) > 0.05 * Crystal.METALLURGICAL.of(Dopant.BORON));
    }

    @Test
    void aSavedPullGrowsOnAsIfNothingHadHappened() {
        double[] solute = new double[Dopant.values().length];
        solute[Dopant.PHOSPHORUS.ordinal()] = 1e17;
        CrystalPull pull = new CrystalPull(Semiconductor.SILICON, 16, solute, true, 1e4, 3);
        for (int i = 0; i < 90; i++) pull.step(1, 3 - 8 * pull.progress());
        CrystalPull read = CrystalPull.restore(pull.snapshot());
        for (int i = 0; i < 400; i++) {
            pull.step(1, 3 - 8 * pull.progress());
            read.step(1, 3 - 8 * read.progress());
        }
        assertArrayEquals(pull.snapshot(), read.snapshot(), 1e-6);
        assertEquals(CrystalPull.State.DONE, pull.state());
        double total = pull.crystal().mean().of(Dopant.PHOSPHORUS) * pull.crystal().length() + pull.scrap().mean().of(Dopant.PHOSPHORUS) * pull.scrap().length();
        assertEquals(1e17, total, 0.03e17);
    }
}
