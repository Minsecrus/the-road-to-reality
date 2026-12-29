package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 青铜模块的每条反应都必须原子守恒；物质的数据与 docs/016 的表一致。 */
class BronzeReactionBalanceTest {
    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void everyReactionConservesAtoms() {
        for (Reaction reaction : BronzeReactions.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
    }

    @Test
    void substancesAreRegisteredAndBehaveAsTheTablesSay() {
        for (Substance substance : BronzeSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
        assertEquals(Substance.Phase.GAS, BronzeSubstances.ARSENIC_TRIOXIDE.phaseAt(900), "white arsenic leaves with the smoke");
        assertEquals(Substance.Phase.SOLID, BronzeSubstances.CASSITERITE.phaseAt(1500));
        assertEquals(Substance.Phase.LIQUID, BronzeSubstances.COPPER_ARSENIDE.phaseAt(1400));
        assertTrue(BronzeSubstances.CASSITERITE.density() > 6.5, "cassiterite is what stays in the pan");
    }
}
