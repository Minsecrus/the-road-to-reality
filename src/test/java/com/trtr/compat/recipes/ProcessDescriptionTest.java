package com.trtr.compat.recipes;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.trtr.chem.BronzeReactions;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Reaction;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Crucible;
import com.trtr.process.Roasting;
import org.junit.jupiter.api.Test;

/**
 * docs/028 配方查看器的描述层里不依赖 Minecraft 的部分：条目的数值必须与规则类现算的一致。
 * 要用物品注册表的类别（陶窑、浇铸、锻打等）由游戏测试 CompatViewerGameTests 覆盖。
 */
class ProcessDescriptionTest {
    private static List<ProcessEntry> of(ProcessCategory category) {
        return PureProcesses.all().stream().filter(entry -> entry.category() == category).toList();
    }

    private static ProcessEntry byId(ProcessCategory category, String id) {
        return of(category).stream().filter(entry -> entry.id().equals(id)).findFirst()
                .orElseThrow(() -> new AssertionError("No entry " + category + "/" + id));
    }

    private static int count(ProcessEntry entry, boolean output, String itemId) {
        int total = 0;
        for (Slot slot : output ? entry.outputs() : entry.inputs()) {
            for (StackRef ref : slot.options()) {
                if (ref.itemId().equals(itemId)) total += ref.count();
            }
        }
        return total;
    }

    @Test
    void everyPureCategoryHasEntries() {
        for (ProcessCategory category : PureProcesses.categories()) {
            assertFalse(of(category).isEmpty(), category + " must not be empty");
        }
        for (ProcessEntry entry : PureProcesses.all()) {
            assertTrue(PureProcesses.categories().contains(entry.category()), "Undeclared category " + entry.category());
        }
    }

    @Test
    void entryIdsAreUniqueAndUsableInResourceLocations() {
        Set<String> seen = new HashSet<>();
        for (ProcessEntry entry : PureProcesses.all()) {
            assertTrue(entry.id().matches("[a-z0-9_./-]+"), "Bad id " + entry.id());
            assertTrue(seen.add(entry.category() + "/" + entry.id()), "Duplicate id " + entry.id());
            assertFalse(entry.conditions().isEmpty(), entry.id() + " needs a conditions line");
        }
    }

    @Test
    void everyRegisteredReactionIsListedWithItsWindow() {
        List<ProcessEntry> entries = of(ProcessCategory.REACTION);
        Set<Reaction> expected = new HashSet<>();
        expected.addAll(TRTRReactions.all());
        expected.addAll(BronzeReactions.all());
        expected.addAll(LimeChemistry.all());
        expected.addAll(Roasting.all());
        expected.addAll(FluidReactions.all());
        expected.addAll(Crucible.reactions().all());
        // 两个模块可能各自定义了同一个 id 的反应（lime_slaking）：笔记本按 id 记，条目也按 id 只列先登记的那条。
        java.util.Map<String, Reaction> first = new java.util.LinkedHashMap<>();
        PureProcesses.allReactions().forEach(reaction -> first.putIfAbsent(reaction.id(), reaction));
        for (Reaction candidate : expected) {
            Reaction reaction = first.get(candidate.id());
            assertNotNull(reaction, candidate.id());
            ProcessEntry entry = byId(ProcessCategory.REACTION, reaction.id());
            assertEquals(reaction.id(), entry.reactionId());
            assertTrue(entry.inputs().isEmpty() && entry.outputs().isEmpty());
            Arg.Equation gated = (Arg.Equation) entry.conditions().get(1).args().get(0);
            assertEquals(reaction.id(), gated.reactionId());
            String equation = gated.text();
            reaction.reactants().keySet().forEach(substance ->
                    assertTrue(equation.contains(substance.formula().toString()), equation));
            reaction.products().keySet().forEach(substance ->
                    assertTrue(equation.indexOf(substance.formula().toString()) >= 0, equation));
            if (reaction.condition().minTempK() > 0) {
                assertEquals(reaction.condition().minTempK(), entry.temperatureK(), 1e-9, reaction.id());
            }
        }
        assertEquals(entries.size(), entries.stream().map(ProcessEntry::id).distinct().count());
        assertEquals("2CuO + C \u2192 2Cu + CO2", PureProcesses.equation(TRTRReactions.CUPRIC_REDUCTION));
    }

    /** 运行时才知道的反应（笔记本目录、脚本定义的）也各得一条；已有的 id 不重复。 */
    @Test
    void extraReactionsAreAppendedOnce() {
        Reaction extra = Reaction.of("compat_test_extra").reactant(TRTRSubstances.COPPER_OXIDE, 2).reactant(TRTRSubstances.CARBON, 1)
                .product(TRTRSubstances.COPPER, 2).product(TRTRSubstances.CARBON_DIOXIDE, 1).build();
        List<ProcessEntry> entries = PureProcesses.reactions(List.of(extra, TRTRReactions.CUPRIC_REDUCTION));
        assertEquals(PureProcesses.reactions().size() + 1, entries.size());
        ProcessEntry entry = entries.stream().filter(e -> e.id().equals("compat_test_extra")).findFirst().orElseThrow();
        assertEquals(new Arg.Named("reaction.trtr.compat_test_extra", "compat_test_extra"), entry.conditions().get(0).args().get(0));
    }

    @Test
    void reactionSitesAreTheRegistriesTheDevicesUse() {
        var sites = PureProcesses.reactionSites();
        assertTrue(sites.get("kiln").containsAll(TRTRReactions.kilnRegistry().all()));
        assertTrue(sites.get("crucible").containsAll(Crucible.reactions().all()));
        assertTrue(sites.get("glass_furnace").contains(LimeChemistry.SODA_GLASS));
        assertTrue(sites.get("roast_heap").containsAll(Roasting.all()) && sites.get("kiln").containsAll(Roasting.all()));
        ProcessEntry lime = byId(ProcessCategory.REACTION, TRTRReactions.LIME_CALCINATION.id());
        Arg.Join where = (Arg.Join) lime.conditions().get(lime.conditions().size() - 1).args().get(0);
        assertTrue(where.parts().contains(Arg.tr("compat.trtr.site.lime_kiln")), where.toString());
    }

    @Test
    void everyCategoryNamesItsWorkstations() {
        for (ProcessCategory category : ProcessCategory.values()) {
            assertFalse(category.workstations().isEmpty(), category.toString());
            assertEquals("compat.trtr.category." + category.key(), category.titleKey());
        }
    }
}
