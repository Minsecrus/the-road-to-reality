package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ScriptChemistry;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.DisabledRecipes;
import com.trtr.compat.CompatWorldModule;
import com.trtr.compat.api.Climate;
import com.trtr.compat.api.ProtectiveSlots;
import com.trtr.compat.kubejs.ScriptApi;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.process.ClimateRules;
import com.trtr.process.Crucible;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 可选模组接入的接线测试（docs/029）。规则由 JUnit 覆盖（ClimateRulesTest、SiteKindsTest、ScriptChemistryTest）。
 * 接缝是全服状态：凡是临时换掉实现的测试都在一刻之内同步跑完并复原，不与别的测试交错。
 * 没装对应模组时，"接入生效"那几条只验证默认实现仍在；用 -Ptrtr.compatRuntime=true 运行时才验证真的接上了。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CompatWorldGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static boolean vanillaCold(Level level, BlockPos pos) {
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    // ---- script API (what the KubeJS binding calls)

    @GameTest(template = "empty")
    public static void scriptApiReachesEveryExtensionPoint(GameTestHelper helper) {
        ScriptApi api = ScriptApi.INSTANCE;

        // (a) substances and reactions; the crucible table grows by exactly the new reaction and keeps its order.
        api.substance("trtr:gametest_zinc", "Zn", 693, 1180, 0xb8c0c8, 7.14);
        api.substance("trtr:gametest_zinc_oxide", "ZnO");
        List<Reaction> crucibleBefore = Crucible.reactions().all();
        Reaction reduction = api.crucibleReaction("gametest_zinc_oxide_reduction",
                Map.of("trtr:gametest_zinc_oxide", 1, "trtr:carbon", 1), Map.of("trtr:gametest_zinc", 1, "trtr:carbon_monoxide", 1), 1220, 0);
        List<Reaction> crucibleAfter = Crucible.reactions().all();
        helper.assertTrue(crucibleAfter.size() == crucibleBefore.size() + 1
                && crucibleAfter.subList(0, crucibleBefore.size()).equals(crucibleBefore)
                && crucibleAfter.get(crucibleBefore.size()) == reduction, "The reaction is appended to the crucible's table");
        Mixture charge = ScriptChemistry.mixture(Map.of("gametest_zinc_oxide", 2, "carbon", 4)).atTemperature(1300);
        helper.assertTrue(Math.abs(Crucible.reactions().settle(charge).amountOf(ScriptChemistry.require("gametest_zinc")) - 2) < 1e-9,
                "and the crucible's solver uses it");

        // (b) default composition
        helper.assertTrue(Compositions.of(new ItemStack(Items.DEAD_BUSH)).isEmpty(), "Unknown to the mod before the script");
        api.composition("minecraft:dead_bush", Map.of("trtr:cellulose", 0.25));
        helper.assertTrue(Math.abs(Compositions.of(new ItemStack(Items.DEAD_BUSH)).amountOf(TRTRSubstances.CELLULOSE) - 0.25) < 1e-9,
                "A scripted default composition is used");
        helper.assertTrue(Compositions.of(new ItemStack(Items.COPPER_INGOT)).amountOf(TRTRSubstances.COPPER) == Compositions.INGOT_MOL,
                "and other items keep theirs");

        // (c) kiln
        helper.assertTrue(!KilnRecipes.accepts(new ItemStack(Items.DEAD_BUSH)), "Not kiln material before the script");
        api.kiln("minecraft:dead_bush", "minecraft:charcoal", 600);
        ItemStack bushes = new ItemStack(Items.DEAD_BUSH, 3);
        helper.assertTrue(KilnRecipes.accepts(bushes) && KilnRecipes.result(bushes, 500) == null, "Below the temperature nothing changes");
        ItemStack fired = KilnRecipes.result(bushes, 700);
        helper.assertTrue(fired != null && fired.is(Items.CHARCOAL) && fired.getCount() == 3, "Above it, the same number of outputs");
        helper.assertTrue(!KilnRecipes.finished(bushes) && KilnRecipes.finished(fired), "and the result is finished");

        // (d) hardness, by id and by tag
        BlockPos at = helper.absolutePos(POS);
        api.rockHardness("minecraft:sponge", 9.5);
        api.rockHardness("#minecraft:wool", 0.25);
        api.toolHardness("minecraft:blaze_rod", 7.25);
        api.toolSpeed("minecraft:blaze_rod", 1.5);
        helper.assertTrue(RockHardness.of(Blocks.SPONGE.defaultBlockState(), helper.getLevel(), at) == 9.5, "Scripted rock hardness");
        helper.assertTrue(RockHardness.of(Blocks.RED_WOOL.defaultBlockState(), helper.getLevel(), at) == 0.25, "by tag as well");
        helper.assertTrue(RockHardness.of(Blocks.GRANITE.defaultBlockState(), helper.getLevel(), at) == 7.0, "Built-in values are untouched");
        helper.assertTrue(RockHardness.ofTool(new ItemStack(Items.BLAZE_ROD)) == 7.25, "Scripted tool hardness");
        helper.assertTrue(RockHardness.speedFactor(new ItemStack(Items.BLAZE_ROD)) == 1.5F
                && RockHardness.speedFactor(new ItemStack(Items.STICK)) == 1.0F, "Scripted speed factor");

        // (f) disabled recipes: additions and removals are applied whenever the list is read.
        var resources = helper.getLevel().getServer().getResourceManager();
        ResourceLocation added = ResourceLocation.withDefaultNamespace("gametest_no_such_recipe");
        ResourceLocation shipped = ResourceLocation.withDefaultNamespace("iron_pickaxe");
        Set<ResourceLocation> plain = DisabledRecipes.read(resources);
        helper.assertTrue(plain.contains(shipped) && !plain.contains(added), "The data pack list as shipped");
        try {
            api.disableRecipe(added.toString());
            api.enableRecipe(shipped.toString());
            Set<ResourceLocation> edited = DisabledRecipes.read(resources);
            helper.assertTrue(edited.contains(added) && !edited.contains(shipped) && edited.size() == plain.size(),
                    "Startup edits: one id added, one taken out");
            ScriptApi.beginServerScripts();
            api.enableRecipe(added.toString());
            ScriptApi.endServerScripts();
            helper.assertTrue(!DisabledRecipes.read(resources).contains(added), "Server scripts are applied after startup scripts");
            ScriptApi.beginServerScripts();
            ScriptApi.endServerScripts();
            helper.assertTrue(DisabledRecipes.read(resources).contains(added), "and forgotten on the next reload of server scripts");
        } finally {
            ScriptApi.resetRecipeEdits();
        }
        if (!ModList.get().isLoaded(CompatWorldModule.KUBEJS)) {
            helper.assertTrue(DisabledRecipes.read(resources).equals(plain), "With the edits dropped the list is as shipped");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void integrationsActivateExactlyWhenTheirModIsPresent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(POS);
        List<String> expected = new ArrayList<>();
        for (String mod : List.of(CompatWorldModule.SERENE_SEASONS, CompatWorldModule.CURIOS, CompatWorldModule.XAERO_MINIMAP,
                CompatWorldModule.JOURNEYMAP, CompatWorldModule.KUBEJS)) {
            if (ModList.get().isLoaded(mod)) expected.add(mod);
        }
        helper.assertTrue(CompatWorldModule.active().equals(expected), "Active integrations " + CompatWorldModule.active() + ", loaded " + expected);

        if (ModList.get().isLoaded(CompatWorldModule.SERENE_SEASONS)) {
            helper.assertTrue("serene_seasons".equals(Climate.get().name()), "Climate is backed by Serene Seasons");
            boolean seasonal = com.trtr.compat.sereneseasons.SereneSeasonsCompat.seasonal(level, pos);
            ClimateRules.Season season = com.trtr.compat.sereneseasons.SereneSeasonsCompat.season(level);
            helper.assertTrue(season != null, "Serene Seasons reports a season");
            helper.assertTrue(Climate.isFreezing(level, pos) == ClimateRules.freezing(vanillaCold(level, pos), seasonal, season)
                    && Climate.isWinter(level, pos) == ClimateRules.winter(vanillaCold(level, pos), seasonal, season)
                    && Climate.windFactor(level, pos) == ClimateRules.windFactor(seasonal, season),
                    "and answers by the season rules (seasonal " + seasonal + ", " + season + ")");
        } else {
            helper.assertTrue(Climate.get() == Climate.DEFAULT, "No seasons mod: default climate");
        }

        if (ModList.get().isLoaded(CompatWorldModule.CURIOS)) {
            helper.assertTrue("curios".equals(ProtectiveSlots.get().name()), "Protective slots are backed by Curios");
            Set<String> slots = com.trtr.compat.curios.CuriosCompat.playerSlots(level);
            helper.assertTrue(slots.containsAll(Set.of("head", "face", "hands", "body")), "Players have the protective slots, got " + slots);
        } else {
            helper.assertTrue(ProtectiveSlots.get() == ProtectiveSlots.DEFAULT, "No Curios: armour slots only");
        }

        if (ModList.get().isLoaded(CompatWorldModule.KUBEJS)) {
            // docs/examples/kubejs is copied into the game directory by gradle/compat/kubejs.gradle.
            helper.assertTrue(TRTRSubstances.byId("example_zinc") != null, "The example startup script defined its substance");
            helper.assertTrue(Crucible.reactions().all().stream().anyMatch(r -> r.id().equals("example_zinc_oxide_reduction")),
                    "and its crucible reaction");
            helper.assertTrue(Compositions.of(new ItemStack(Items.AMETHYST_SHARD)).amountOf(TRTRSubstances.SILICA) == 1.0, "and a composition");
            ItemStack dye = KilnRecipes.result(new ItemStack(Items.CACTUS, 2), 700);
            helper.assertTrue(dye != null && dye.is(Items.GREEN_DYE) && dye.getCount() == 2, "and a kiln rule");
            helper.assertTrue(RockHardness.of(Blocks.OBSIDIAN.defaultBlockState(), level, pos) == 6.0
                    && RockHardness.of(Blocks.TERRACOTTA.defaultBlockState(), level, pos) == 3.5, "and rock hardness");
            helper.assertTrue(RockHardness.ofTool(new ItemStack(Items.GOLDEN_PICKAXE)) == 2.8
                    && RockHardness.speedFactor(new ItemStack(Items.GOLDEN_PICKAXE)) == 1.5F, "and tool hardness and speed");
            helper.assertTrue(RockHardness.ofTool(new ItemStack(Items.GOLDEN_SHOVEL)) == 2.8, "The TRTREvents.register listener ran");
            Set<ResourceLocation> disabled = DisabledRecipes.current();
            helper.assertTrue(disabled.contains(ResourceLocation.withDefaultNamespace("blast_furnace")), "Startup script disabled a recipe");
            helper.assertTrue(disabled.contains(ResourceLocation.withDefaultNamespace("smoker")), "Server script disabled a recipe");
            helper.assertTrue(!disabled.contains(ResourceLocation.withDefaultNamespace("furnace_minecart")), "Server script re-enabled a recipe");
            var recipes = level.getRecipeManager();
            helper.assertTrue(recipes.byKey(ResourceLocation.withDefaultNamespace("blast_furnace")).isEmpty()
                    && recipes.byKey(ResourceLocation.withDefaultNamespace("smoker")).isEmpty()
                    && recipes.byKey(ResourceLocation.withDefaultNamespace("furnace_minecart")).isPresent(), "and the recipe manager agrees");
        }
        helper.succeed();
    }
}
