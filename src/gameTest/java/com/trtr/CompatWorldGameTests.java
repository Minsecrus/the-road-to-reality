package com.trtr;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ScriptChemistry;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.DisabledRecipes;
import com.trtr.compat.CompatWorldModule;
import com.trtr.compat.api.Climate;
import com.trtr.compat.api.MapMarkers;
import com.trtr.compat.api.ProtectiveSlots;
import com.trtr.compat.api.Sites;
import com.trtr.compat.kubejs.ScriptApi;
import com.trtr.compat.map.SiteMarkerNetwork;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.forge.ForgeEvents;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.mining.RockHardness;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.SourceBlockEntity;
import com.trtr.process.ClimateRules;
import com.trtr.process.Crucible;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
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

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "compat-test"));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(POS);
        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    private static boolean vanillaCold(Level level, BlockPos pos) {
        return level.getBiome(pos).value().coldEnoughToSnow(pos);
    }

    private static <T extends MechanicalBlockEntity> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        @SuppressWarnings("unchecked")
        T entity = (T) helper.getBlockEntity(pos);
        helper.assertTrue(entity.ensureJoined(), "Node joins its network at " + pos);
        return entity;
    }

    private static double supply(GameTestHelper helper, BlockPos pos) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos)).supply();
    }

    private static Climate.Service fixed(boolean freezing, double wind) {
        return new Climate.Service() {
            @Override
            public boolean isFreezing(Level level, BlockPos pos) {
                return freezing;
            }

            @Override
            public boolean isWinter(Level level, BlockPos pos) {
                return freezing;
            }

            @Override
            public double windFactor(Level level, BlockPos pos) {
                return wind;
            }
        };
    }

    // ---- climate

    @GameTest(template = "empty")
    public static void defaultClimateIsTheColdBiomeRule(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos ground = helper.absolutePos(POS);
        // Biome temperature falls with height, so far above the world the same column is "cold enough to snow":
        // both answers of the old rule are exercised without needing a snowy biome in the test world.
        List<BlockPos> samples = List.of(ground, ground.above(40), ground.atY(2000), ground.atY(6000), ground.offset(300, 0, -200));
        Set<Boolean> seen = new HashSet<>();
        for (BlockPos pos : samples) {
            boolean cold = vanillaCold(level, pos);
            seen.add(cold);
            helper.assertTrue(Climate.DEFAULT.isFreezing(level, pos) == cold, "Default freezing is the biome rule at " + pos);
            helper.assertTrue(Climate.DEFAULT.isWinter(level, pos) == cold, "Default winter is the biome rule at " + pos);
            helper.assertTrue(Climate.coldBiome(level, pos) == cold, "coldBiome is the vanilla test at " + pos);
            helper.assertTrue(Climate.DEFAULT.windFactor(level, pos) == 1.0, "No seasonal wind by default");
        }
        helper.assertTrue(seen.size() == 2, "The samples must cover a cold and a mild position, got " + seen);
        helper.assertTrue("default".equals(Climate.DEFAULT.name()), "The default names itself");
        if (!ModList.get().isLoaded(CompatWorldModule.SERENE_SEASONS)) {
            helper.assertTrue(Climate.get() == Climate.DEFAULT, "Without a seasons mod the default stays installed");
            for (BlockPos pos : samples) {
                helper.assertTrue(Climate.isFreezing(level, pos) == vanillaCold(level, pos)
                        && Climate.isWinter(level, pos) == vanillaCold(level, pos) && Climate.windFactor(level, pos) == 1.0,
                        "The installed climate behaves as before at " + pos);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", skyAccess = true)
    public static void waterWheelAndWindmillAskTheClimate(GameTestHelper helper) {
        Climate.Service before = Climate.get();
        try {
            Climate.set(fixed(false, 1.0));
            BlockPos wheelPos = new BlockPos(2, 3, 2);
            place(helper, wheelPos, PowerModule.UNDERSHOT_WHEEL.get().defaultBlockState());
            helper.setBlock(wheelPos.below(), Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3));
            helper.assertTrue(Math.abs(supply(helper, wheelPos) - MechanicalPower.UNDERSHOT_WATTS) < 1e-6,
                    "In a mild climate the wheel turns, got " + supply(helper, wheelPos));
            Climate.set(fixed(true, 1.0));
            helper.assertTrue(supply(helper, wheelPos) == 0, "When the climate says frozen the wheel stops");
            Climate.set(Climate.DEFAULT);
            helper.assertTrue((supply(helper, wheelPos) == 0) == vanillaCold(helper.getLevel(), helper.absolutePos(wheelPos)),
                    "With the default climate it follows the biome, as it did before the seam");
            helper.setBlock(wheelPos.below(), Blocks.AIR);

            BlockPos millPos = new BlockPos(5, 4, 5);
            Climate.set(fixed(false, 1.0));
            SourceBlockEntity mill = place(helper, millPos, PowerModule.WINDMILL.get().defaultBlockState());
            double calm = supply(helper, millPos);
            Climate.set(fixed(false, 0.5));
            double halved = supply(helper, millPos);
            helper.assertTrue(calm > 0 && Math.abs(halved - calm * 0.5) < 1e-6 && Math.abs(mill.output() - halved) < 1e-6,
                    "The windmill's power is scaled by the climate's wind factor: " + calm + " -> " + halved);
        } finally {
            Climate.set(before);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void chainPumpFreezesOnlyWhenAnIntegrationSaysSo(GameTestHelper helper) {
        BlockPos pumpPos = new BlockPos(2, 4, 2);
        helper.setBlock(pumpPos.below(3), Blocks.WATER);
        ChainPumpBlockEntity pump = place(helper, pumpPos,
                PowerModule.CHAIN_PUMP.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH));
        if (!ModList.get().isLoaded(CompatWorldModule.SERENE_SEASONS)) {
            Climate.Service before = Climate.get();
            try {
                Climate.set(fixed(true, 1.0));
                helper.assertTrue(!pump.frozen() && pump.demandWatts() == MechanicalPower.pump(3),
                        "Without a seasons mod the pump never freezes, whatever the climate (unchanged behaviour)");
            } finally {
                Climate.set(before);
            }
        }
        try {
            ChainPumpBlockEntity.setFreezeTest((level, pos) -> true);
            helper.assertTrue(pump.frozen() && pump.demandWatts() == 0, "A frozen intake takes no power");
            MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pumpPos));
            helper.assertTrue(pump.collectedMb() == 0, "and lifts no water");
            helper.assertBlockPresent(Blocks.WATER, pumpPos.below(3));
        } finally {
            ChainPumpBlockEntity.setFreezeTest(ModList.get().isLoaded(CompatWorldModule.SERENE_SEASONS)
                    ? com.trtr.compat.sereneseasons.SereneSeasonsCompat::surfaceWaterFrozen : (level, pos) -> false);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void phosphoricIronIsBrittleWhereTheClimateIsCold(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos pos = helper.absolutePos(POS);
        helper.setBlock(POS, Blocks.STONE);
        var phosphorus = TRTRSubstances.defineIfAbsent("phosphorus", "P", 317, 553, 0xd8c890, 1.82);
        Mixture brittle = Workpieces.wroughtIron(30).plus(phosphorus, 0.5);
        Climate.Service before = Climate.get();
        try {
            ItemStack probe = new ItemStack(ToolKind.PICKAXE.tool());
            Workpieces.setComposition(probe, brittle);
            helper.assertTrue(Workpieces.toughness(probe, true) < Workpieces.toughness(probe, false),
                    "Phosphorus costs toughness in the cold only");

            Climate.set(fixed(false, 1.0));
            for (int i = 0; i < 400; i++) {
                ItemStack tool = probe.copy();
                player.setItemSlot(EquipmentSlot.MAINHAND, tool);
                ForgeEvents.onColdBreak(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
                helper.assertTrue(!player.getMainHandItem().isEmpty(), "In a mild climate phosphoric iron never snaps");
            }
            Climate.set(fixed(true, 1.0));
            int snapped = 0;
            for (int i = 0; i < 400; i++) {
                player.setItemSlot(EquipmentSlot.MAINHAND, probe.copy());
                ForgeEvents.onColdBreak(new BlockEvent.BreakEvent(level, pos, level.getBlockState(pos), player));
                if (player.getMainHandItem().isEmpty()) snapped++;
            }
            helper.assertTrue(snapped > 0, "In a freezing climate it snaps now and then, got " + snapped + " of 400");
        } finally {
            Climate.set(before);
        }
        helper.succeed();
    }

    // ---- protective slots

    @GameTest(template = "empty")
    public static void defaultProtectiveSlotsAreTheArmourSlots(GameTestHelper helper) {
        FakePlayer player = player(helper);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
        player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.LEATHER_BOOTS));
        List<ItemStack> worn = new ArrayList<>();
        ProtectiveSlots.DEFAULT.worn(player).forEach(worn::add);
        helper.assertTrue(worn.size() == 4, "Four armour slots, got " + worn.size());
        helper.assertTrue(worn.stream().filter(stack -> !stack.isEmpty()).count() == 1
                && worn.stream().anyMatch(stack -> stack.is(Items.LEATHER_HELMET)), "The helmet is worn; what is held is not");
        List<ItemStack> installed = new ArrayList<>();
        ProtectiveSlots.worn(player).forEach(installed::add);
        helper.assertTrue(installed.stream().anyMatch(stack -> stack.is(Items.LEATHER_HELMET))
                && installed.stream().noneMatch(stack -> stack.is(Items.LEATHER_BOOTS)), "The installed service sees the armour too");
        for (var tag : List.of(ProtectiveSlots.GOGGLES, ProtectiveSlots.MASK, ProtectiveSlots.GLOVES, ProtectiveSlots.APRON)) {
            helper.assertTrue(BuiltInRegistries.ITEM.getTag(tag).isPresent(), "Tag is defined: " + tag.location());
            helper.assertTrue(!ProtectiveSlots.wearing(player, tag), "A leather helmet is not " + tag.location());
        }
        if (!ModList.get().isLoaded(CompatWorldModule.CURIOS)) {
            helper.assertTrue(ProtectiveSlots.get() == ProtectiveSlots.DEFAULT, "Without Curios the default stays installed");
        }
        helper.succeed();
    }

    // ---- map markers

    @GameTest(template = "empty")
    public static void defaultMapMarkersDoNothingAndSitesAreSafeToMark(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = helper.absolutePos(POS);
        MapMarkers.NONE.add(player, pos, "", Sites.ORE_SITE);
        MapMarkers.NONE.add(player, pos, "x".repeat(500), "no such kind");
        helper.assertTrue("none".equals(MapMarkers.NONE.name()), "The default names itself");

        // The installed service only talks to real clients that know the channel; a fake player has neither.
        int sent = SiteMarkerNetwork.sent();
        helper.assertTrue(MapMarkers.get() == SiteMarkerNetwork.SERVICE, "The network service is installed");
        Sites.mark(player, pos, Sites.ORE_SITE);
        Sites.mark(player, pos, Sites.SETTLEMENT, "Riverside");
        Sites.mark(player, pos, Sites.FURNACE, null);
        Sites.mark(player, pos, "volcano");
        helper.assertTrue(SiteMarkerNetwork.sent() == sent, "Nothing is sent to a player without the channel");

        // And callers go through whatever is installed.
        List<String> seen = new ArrayList<>();
        MapMarkers.Service before = MapMarkers.get();
        try {
            MapMarkers.set((who, where, label, kind) -> seen.add(kind + "|" + label + "|" + where.equals(pos)));
            Sites.mark(player, pos, " Ore_Site ");
            Sites.mark(player, pos, "volcano", "Smoking hill");
        } finally {
            MapMarkers.set(before);
        }
        helper.assertTrue(seen.equals(List.of("ore_site||true", "site|Smoking hill|true")), "Kinds are normalised on the way: " + seen);
        helper.succeed();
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

    // ---- the integrations themselves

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
