package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 代码里的每条反应都必须原子守恒；docs/016 的表由 scripts/check_reactions.py 另行校验。 */
class ReactionBalanceTest {

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void everyReactionConservesAtoms() {
        for (Reaction reaction : TRTRReactions.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
    }

    @Test
    void substanceIdsResolve() {
        for (Substance substance : TRTRSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
    }
}
