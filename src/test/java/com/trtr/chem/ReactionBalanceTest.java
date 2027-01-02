package com.trtr.chem;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import com.trtr.mineworks.MineGearChemistry;
import com.trtr.process.CementRules;
import com.trtr.process.Roasting;
import com.trtr.process.geo.GeoReactions;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 代码里全部模块的反应都原子守恒，按限制反应物转化；docs/016 的表由 scripts/check_reactions.py 另行校验。 */
class ReactionBalanceTest {
    private static final List<Reaction> ALL = Stream.of(TRTRReactions.all(), BronzeReactions.all(), LimeChemistry.all(),
            IronChemistry.all(), IronworksChemistry.all(), LeadSilverReactions.all(), FluidReactions.all(),
            ChemWorksReactions.all(), ElectricReactions.all(), SynthesisReactions.all(), LateChemReactions.all(),
            MineSubstances.all(), RareMetals.all(), com.trtr.vacuum.VacuumChemistry.all(), MineGearChemistry.all(), CementRules.all(), Roasting.all(),
            GeoReactions.all(), OrganicReactions.all(), PharmaReactions.all(),
            com.trtr.process.Saponification.all()).flatMap(List::stream).distinct().toList();

    @Test
    void everyReactionConservesAtomsAndUsesUpItsLimitingReactant() {
        for (Reaction reaction : ALL) {
            Reaction.Condition condition = reaction.condition();
            Mixture charge = Mixture.empty(Math.min(condition.maxTempK(), condition.minTempK() + 1));
            double extent = Double.MAX_VALUE;
            double share = 1;
            for (var reactant : reaction.reactants().entrySet()) {
                charge = charge.plus(reactant.getKey(), reactant.getValue() * share);
                extent = Math.min(extent, share);
                share *= 0.7;
            }
            if (condition.catalyst() != null) charge = charge.plus(condition.catalyst(), 0.1);
            Reaction.Result result = reaction.solve(charge);
            assertEquals(extent, result.extent(), 1e-9, reaction.id());
            Atoms.assertConserved(Atoms.of(charge), Atoms.of(result.output()), reaction.id());
        }
    }

    /** 笔记本、查看器和译文都按 id 记：同一个 id 只许是同一个方程式。 */
    @Test
    void anIdNamesOneEquationAndEverySubstanceResolves() {
        Set<String> equations = new HashSet<>();
        Set<String> ids = new HashSet<>();
        for (Reaction reaction : ALL) {
            ids.add(reaction.id());
            equations.add(reaction.id() + reaction.reactants() + reaction.products());
        }
        assertTrue(ids.size() > 100, "reactions listed: " + ids.size());
        assertEquals(ids.size(), equations.size(), () -> "ids used twice: " + ids.stream()
                .filter(id -> ALL.stream().filter(reaction -> reaction.id().equals(id))
                        .map(reaction -> "" + reaction.reactants() + reaction.products()).distinct().count() > 1).toList());
        for (Substance substance : TRTRSubstances.all()) {
            assertEquals(substance, TRTRSubstances.byId(substance.id()));
        }
    }
}
