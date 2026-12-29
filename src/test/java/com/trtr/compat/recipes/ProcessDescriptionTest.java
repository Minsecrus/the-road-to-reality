package com.trtr.compat.recipes;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.trtr.chem.BronzeReactions;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Crucible;
import com.trtr.process.FireSetting;
import com.trtr.process.KilnRules;
import com.trtr.process.LimeRules;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.Roasting;
import com.trtr.process.RockDamage;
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
    void charcoalHeapYieldsComeFromTheHeapRules() {
        ProcessEntry sealed = byId(ProcessCategory.CHARCOAL_HEAP, "open_0");
        assertEquals(CharcoalHeap.simulate(0), count(sealed, true, "minecraft:charcoal"));
        assertEquals(1, count(sealed, false, "trtr:firewood_stack"));
        for (ProcessEntry entry : of(ProcessCategory.CHARCOAL_HEAP)) {
            int openFaces = Integer.parseInt(entry.id().substring("open_".length()));
            assertEquals(CharcoalHeap.simulate(openFaces), count(entry, true, "minecraft:charcoal"), entry.id());
        }
        assertTrue(of(ProcessCategory.CHARCOAL_HEAP).size() > 1, "Leaky heaps must be shown too");
    }

    @Test
    void washingEntriesCarryTheWashedComposition() {
        ProcessEntry entry = byId(ProcessCategory.DRESSING, "wash_malachite_rich");
        Mixture ore = entry.inputs().get(0).options().get(0).composition();
        Mixture washed = entry.outputs().get(0).options().get(0).composition();
        assertTrue(KilnRules.sameComposition(Ores.malachite(Ores.Grade.RICH), ore));
        assertTrue(KilnRules.sameComposition(OreDressing.wash(ore), washed));
        assertTrue(washed.amountOf(TRTRSubstances.SILICA) < ore.amountOf(TRTRSubstances.SILICA) * 0.2, "Gangue goes");
    }

    /** 条目上的产物数必须等于拿同样的料真的跑一遍坩埚的结果。 */
    @Test
    void crucibleExamplesAgreeWithTheCrucible() {
        for (int pieces : PureProcesses.EXAMPLE_CHARCOAL) {
            ProcessEntry entry = byId(ProcessCategory.CRUCIBLE, "copper_charcoal_" + pieces);
            assertEquals(PureProcesses.EXAMPLE_CONCENTRATES, count(entry, false, "trtr:ore_concentrate"));
            assertEquals(pieces, count(entry, false, "minecraft:charcoal"));

            Crucible crucible = new Crucible();
            Mixture concentrate = OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
            for (int i = 0; i < PureProcesses.EXAMPLE_CONCENTRATES; i++) {
                assertTrue(crucible.add(concentrate));
            }
            assertTrue(crucible.add(Mixture.of(293, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL * pieces)));
            double temperature = Heat.furnaceTarget(Heat.Fuel.CHARCOAL, true);
            assertEquals(temperature, entry.temperatureK(), 1e-9);
            for (int second = 0; second < PureProcesses.SMELT_SECONDS; second++) {
                crucible.step(temperature, false);
            }
            int ingots = (int) Math.floor(crucible.pourable() / 10 + 1e-9);
            String metal = MaterialProperties.isIngotGrade(crucible.metal()) ? "minecraft:copper_ingot" : "trtr:crude_copper";
            assertEquals(ingots, count(entry, true, metal), "charcoal " + pieces);
            assertEquals(ingots, count(entry, true, "minecraft:copper_ingot") + count(entry, true, "trtr:crude_copper"));
        }
    }

    @Test
    void crucibleNotesTellUnderFromOverCarbon() {
        List<String> none = byId(ProcessCategory.CRUCIBLE, "copper_charcoal_0").conditions().stream().map(Cond::key).toList();
        assertTrue(none.contains("crucible_under_carbon"), "No charcoal leaves the copper in the slag: " + none);
        assertEquals(0, count(byId(ProcessCategory.CRUCIBLE, "copper_charcoal_0"), true, "minecraft:copper_ingot"));
        ProcessEntry one = byId(ProcessCategory.CRUCIBLE, "copper_charcoal_1");
        assertTrue(count(one, true, "minecraft:copper_ingot") + count(one, true, "trtr:crude_copper") >= 1, "One charcoal smelts copper");
        assertFalse(one.conditions().stream().anyMatch(cond -> cond.key().equals("crucible_under_carbon")));
        List<String> many = byId(ProcessCategory.CRUCIBLE, "copper_charcoal_4").conditions().stream().map(Cond::key).toList();
        assertTrue(many.contains("crucible_over_carbon"), "Four charcoal is too much: " + many);
        assertFalse(many.contains("crucible_under_carbon"));
    }

    /** 开盖吹炼的秒数是跑出来的：少一秒还不够锭的成色。 */
    @Test
    void refiningEntryStatesTheSecondsTheCrucibleNeeds() {
        ProcessEntry refined = byId(ProcessCategory.CRUCIBLE, "copper_refined");
        double seconds = ((Arg.Num) refined.conditions().get(0).args().get(0)).value();
        double temperature = PureProcesses.blastTemperature();
        Crucible crucible = PureProcesses.smelt(
                PureProcesses.copperCharge(PureProcesses.EXAMPLE_CONCENTRATES, PureProcesses.REFINE_CHARCOAL), temperature);
        assertFalse(MaterialProperties.isIngotGrade(crucible.metal()), "Straight from the charge it is crude copper");
        for (int second = 0; second < seconds - 1; second++) {
            crucible.step(temperature, true);
        }
        assertFalse(MaterialProperties.isIngotGrade(crucible.metal()), "One second short is still crude");
        crucible.step(temperature, true);
        assertTrue(MaterialProperties.isIngotGrade(crucible.metal()));
        assertEquals((int) Math.floor(crucible.pourable() / 10 + 1e-9), count(refined, true, "minecraft:copper_ingot"));
        assertTrue(count(refined, true, "minecraft:copper_ingot") >= 1);
    }

    @Test
    void bronzeEntriesFollowTheAlloyRules() {
        ProcessEntry tenth = byId(ProcessCategory.BRONZE, "alloy_9_1");
        Mixture metal = PureProcesses.smelt(PureProcesses.bronzeCharge(9, 1), PureProcesses.blastTemperature()).metal();
        assertTrue(CopperAlloy.isBronze(metal));
        assertEquals(10, count(tenth, true, "trtr:bronze_ingot"));
        assertTrue(tenth.conditions().stream().anyMatch(cond -> cond.key().equals("bronze_harder")));
        Mixture ingot = tenth.outputs().get(0).options().get(0).composition();
        assertEquals(CopperAlloy.tin(metal), CopperAlloy.tin(ingot), 1e-6, "An ingot has the melt's composition");
        ProcessEntry fifth = byId(ProcessCategory.BRONZE, "alloy_8_2");
        boolean brittle = CopperAlloy.workLimit(PureProcesses.bronzeCharge(8, 2)) == 0;
        assertEquals(brittle, fifth.conditions().stream().anyMatch(cond -> cond.key().equals("bronze_brittle")));
    }

    @Test
    void rockBreakingFiguresComeFromTheDamageRules() {
        double hardness = PureProcesses.REFERENCE_ROCK_HARDNESS;
        Arg.Num blows = (Arg.Num) byId(ProcessCategory.ROCK_BREAKING, "hammer").conditions().get(1).args().get(0);
        assertEquals(RockDamage.actionsToBreak(0, RockDamage.HAMMER_STRIKE, hardness), blows.value(), 1e-9);
        ProcessEntry fire = byId(ProcessCategory.ROCK_BREAKING, "fire_setting");
        double heated = FireSetting.heatFor(FireSetting.AMBIENT_K, PureProcesses.FIRE_SETTING_SECONDS);
        assertEquals(heated, fire.temperatureK(), 1e-9);
        Arg.Num rounds = (Arg.Num) fire.conditions().get(1).args().get(1);
        assertEquals(FireSetting.quenchesToBreak(heated, hardness), rounds.value(), 1e-9);
        assertTrue(heated >= FireSetting.MIN_SHOCK_K, "The example fire must be hot enough to shock the rock");
        int seconds = PureProcesses.secondsToShockHeat();
        assertTrue(FireSetting.heatFor(FireSetting.AMBIENT_K, seconds) >= FireSetting.MIN_SHOCK_K);
        assertTrue(FireSetting.heatFor(FireSetting.AMBIENT_K, seconds - 1) < FireSetting.MIN_SHOCK_K);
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

    /** 陶窑条目的温度是用这个搜索从规则里问出来的：它必须正好落在规则翻转的那 1 K 上。 */
    @Test
    void thresholdsSitExactlyWhereTheRulesFlip() {
        double earthenware = Thresholds.lowest(t -> KilnRules.ceramicStage(t) != KilnRules.CeramicStage.RAW, 400, 1600);
        assertNotSame(KilnRules.CeramicStage.RAW, KilnRules.ceramicStage(earthenware));
        assertSame(KilnRules.CeramicStage.RAW, KilnRules.ceramicStage(earthenware - 1));
        double stoneware = Thresholds.lowest(t -> KilnRules.ceramicStage(t) == KilnRules.CeramicStage.STONEWARE, 400, 1600);
        assertSame(KilnRules.CeramicStage.STONEWARE, KilnRules.ceramicStage(stoneware));
        assertNotSame(KilnRules.CeramicStage.STONEWARE, KilnRules.ceramicStage(stoneware - 1));
        assertTrue(stoneware > earthenware);
        double quicklime = Thresholds.lowest(
                t -> LimeRules.product(LimeRules.limestone(), t) == LimeRules.LimeProduct.QUICKLIME, 400, 1600);
        assertEquals(TRTRReactions.LIME_CALCINATION.condition().minTempK(), quicklime, 1.0);
        assertTrue(Double.isNaN(Thresholds.lowest(t -> false, 400, 1600)));
        assertEquals(400, Thresholds.lowest(t -> true, 400, 1600));
    }

    @Test
    void layoutKeepsSlotsApartFromTheText() {
        assertEquals(0, EntryLayout.textY(0));
        assertTrue(EntryLayout.textY(2) >= 2 * EntryLayout.SLOT);
        assertEquals(3, EntryLayout.rows(7, 2));
        assertEquals(2, EntryLayout.rows(1, 3));
        assertTrue(EntryLayout.inputX(2) + EntryLayout.SLOT <= EntryLayout.ARROW_X);
        assertTrue(EntryLayout.ARROW_X + EntryLayout.ARROW_WIDTH <= EntryLayout.OUTPUT_X);
        assertTrue(EntryLayout.outputX(1) + EntryLayout.SLOT <= EntryLayout.WIDTH);
    }

    @Test
    void everyCategoryNamesItsWorkstations() {
        for (ProcessCategory category : ProcessCategory.values()) {
            assertFalse(category.workstations().isEmpty(), category.toString());
            assertEquals("compat.trtr.category." + category.key(), category.titleKey());
        }
    }
}
