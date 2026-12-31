package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import com.trtr.civ.CivModule;
import com.trtr.civ.CivSavedData;
import com.trtr.civ.Civilization;
import com.trtr.civ.CivilizationEvent;
import com.trtr.civ.DisabledRecipes;
import com.trtr.civ.Milestone;
import com.trtr.civ.WildWorld;
import com.trtr.process.CivLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 世界模块接线测试（docs/021 一、二、六、七）。等级规则由 JUnit 覆盖（CivLedgerTest）。
 * 文明等级和游戏规则是全服状态：每个测试在一刻之内同步跑完，开头和结尾都复位，不与别的测试交错。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CivGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void rule(GameTestHelper helper, GameRules.Key<GameRules.BooleanValue> key, boolean value) {
        MinecraftServer server = helper.getLevel().getServer();
        server.getGameRules().getRule(key).set(value, server);
    }

    /** 回到新世界的状态：等级 0、不分队伍、限制生效。 */
    private static void reset(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        rule(helper, CivModule.civTeamScopeRule(), true);
        for (String scope : new ArrayList<>(CivSavedData.get(server).ledger().snapshot().keySet())) {
            Civilization.set(server, scope, 0);
        }
        rule(helper, CivModule.civTeamScopeRule(), false);
        Civilization.set(server, CivLedger.SERVER, 0);
        rule(helper, CivModule.vanillaStructuresRule(), false);
    }

    /** 玩家亲手杀死的怪物的掉落，rolls 个种子。 */
    private static List<ItemStack> kills(GameTestHelper helper, EntityType<? extends Mob> type, int rolls) {
        Mob mob = type.create(helper.getLevel());
        mob.setPos(Vec3.atCenterOf(helper.absolutePos(POS)));
        FakePlayer killer = player(helper, "civ-hunter");
        LootParams params = new LootParams.Builder(helper.getLevel())
                .withParameter(LootContextParams.THIS_ENTITY, mob)
                .withParameter(LootContextParams.ORIGIN, mob.position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, helper.getLevel().damageSources().playerAttack(killer))
                .withParameter(LootContextParams.ATTACKING_ENTITY, killer)
                .withParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, killer)
                .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, killer)
                .create(LootContextParamSets.ENTITY);
        List<ItemStack> all = new ArrayList<>();
        LootTable table = helper.getLevel().getServer().reloadableRegistries().getLootTable(type.getDefaultLootTable());
        for (int seed = 1; seed <= rolls; seed++) {
            all.addAll(table.getRandomItems(params, seed));
        }
        return all;
    }

    private static boolean any(List<ItemStack> loot, Predicate<ItemStack> test) {
        return loot.stream().anyMatch(test);
    }

    private static boolean has(List<ItemStack> loot, Item item) {
        return any(loot, stack -> stack.is(item));
    }

    @GameTest(template = "empty")
    public static void milestoneRaisesLevelOnceAndPersists(GameTestHelper helper) {
        reset(helper);
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        List<CivilizationEvent.LevelChanged> events = new ArrayList<>();
        Consumer<CivilizationEvent.LevelChanged> listener = events::add;
        NeoForge.EVENT_BUS.addListener(CivilizationEvent.LevelChanged.class, listener);
        try {
            helper.assertTrue(Civilization.level(level) == 0, "A new world starts in the wilderness");
            helper.assertTrue(Civilization.reach(level, Milestone.FIRED_POTTERY), "First pottery raises the level");
            helper.assertFalse(Civilization.reach(level, Milestone.FIRED_POTTERY), "The same milestone counts once");
            helper.assertTrue(Civilization.level(level) == 1, "Level 1 after pottery");
            helper.assertTrue(events.size() == 1, "Exactly one event for one level change, got " + events.size());
            var first = events.getFirst();
            helper.assertTrue(first.getOldLevel() == 0 && first.getNewLevel() == 1 && first.getNewWorldLevel() == 1
                    && first.getMilestone() == Milestone.FIRED_POTTERY && first.isServerScope(), "Event content");

            helper.assertTrue(Civilization.reach(level, Milestone.BRONZE), "A later milestone raises further");
            helper.assertFalse(Civilization.reach(level, Milestone.COPPER_TOOL), "An earlier milestone cannot lower it");
            helper.assertTrue(Civilization.level(level) == 3 && events.size() == 2, "Level 3 after bronze");

            CivSavedData data = CivSavedData.get(server);
            helper.assertTrue(data.isDirty(), "A level change must mark the saved data dirty");
            CompoundTag saved = data.save(new CompoundTag(), server.registryAccess());
            CivSavedData loaded = CivSavedData.load(saved, server.registryAccess());
            helper.assertTrue(loaded.ledger().worldLevel() == 3, "The level survives a save and load");
            helper.assertTrue(server.overworld().getDataStorage().get(CivSavedData.FACTORY, CivSavedData.NAME) == data,
                    "The level lives in the overworld's data storage");
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
            reset(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void teamScopeKeepsTeamsApartButWorldFollowsTheHighest(GameTestHelper helper) {
        reset(helper);
        ServerLevel level = helper.getLevel();
        var scoreboard = level.getServer().getScoreboard();
        PlayerTeam red = scoreboard.addPlayerTeam("trtr_civ_red");
        try {
            FakePlayer smith = player(helper, "civ-red-smith");
            FakePlayer loner = player(helper, "civ-loner");
            scoreboard.addPlayerToTeam(smith.getScoreboardName(), red);
            rule(helper, CivModule.civTeamScopeRule(), true);
            helper.assertTrue(Civilization.reach(smith, Milestone.BRONZE), "The team reaches bronze");
            helper.assertTrue(Civilization.level(smith) == 3, "Team level");
            helper.assertTrue(Civilization.level(loner) == 0, "Players outside the team stay behind");
            helper.assertTrue(Civilization.level(level) == 3, "World content follows the most advanced team");
            helper.assertTrue(Civilization.reach(loner, Milestone.FIRED_POTTERY) && Civilization.level(loner) == 1,
                    "The teamless share the server record");
            rule(helper, CivModule.civTeamScopeRule(), false);
            helper.assertTrue(Civilization.level(loner) == 3, "Server scope: everyone shares the highest level");
        } finally {
            reset(helper);
            scoreboard.removePlayerTeam(red);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void monstersYieldNoMetalOrCrops(GameTestHelper helper) {
        reset(helper);
        try {
            ServerLevel level = helper.getLevel();
            List<ItemStack> zombie = kills(helper, EntityType.ZOMBIE, 4000);
            helper.assertTrue(has(zombie, Items.ROTTEN_FLESH), "Zombies still drop rotten flesh");
            for (Item gone : List.of(Items.IRON_INGOT, Items.CARROT, Items.POTATO, Items.BAKED_POTATO)) {
                helper.assertFalse(has(zombie, gone), "A zombie dropped " + gone);
            }
            List<ItemStack> drowned = kills(helper, EntityType.DROWNED, 1000);
            helper.assertTrue(has(drowned, Items.ROTTEN_FLESH), "Drowned still drop rotten flesh");
            helper.assertFalse(has(drowned, Items.COPPER_INGOT), "A drowned dropped copper");
            helper.assertTrue(has(kills(helper, EntityType.SKELETON, 200), Items.BONE), "Skeletons keep their drops");
            helper.assertFalse(has(kills(helper, EntityType.IRON_GOLEM, 50), Items.IRON_INGOT), "Golems yield no iron");

            // 身上的装备照样拿着，但不掉落
            Mob armed = EntityType.DROWNED.create(level);
            armed.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
            armed.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            armed.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.NAUTILUS_SHELL));
            helper.assertTrue(WildWorld.denyBannedEquipmentDrops(armed, 0) == 2, "Trident and iron helmet lose their drop");
            helper.assertTrue(armed.getMainHandItem().is(Items.TRIDENT), "The drowned keeps its trident to fight with");
            helper.assertTrue(WildWorld.denyBannedEquipmentDrops(armed, 4) == 1, "In the iron age only the trident is denied");
            armed.setPersistenceRequired();
            helper.assertTrue(WildWorld.denyBannedEquipmentDrops(armed, 0) == 0, "Mobs carrying picked-up items are left alone");
            Mob archer = EntityType.SKELETON.create(level);
            archer.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            helper.assertTrue(WildWorld.denyBannedEquipmentDrops(archer, 0) == 0, "The skeleton's bow still drops");
        } finally {
            reset(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void mineshaftsLoseRailsButKeepChestCarts(GameTestHelper helper) {
        reset(helper);
        try {
            ServerLevel level = helper.getLevel();
            Vec3 at = Vec3.atCenterOf(helper.absolutePos(POS));
            MinecartChest relic = new MinecartChest(level, at.x, at.y, at.z);
            relic.setLootTable(BuiltInLootTables.ABANDONED_MINESHAFT, 1L);
            helper.assertTrue(level.addFreshEntity(relic), "A mineshaft chest cart enters the world");
            relic.discard();
            MinecartChest own = new MinecartChest(level, at.x, at.y, at.z);
            helper.assertTrue(level.addFreshEntity(own), "A player's own chest cart is untouched");
            own.discard();

            helper.setBlock(POS.below(), Blocks.STONE);
            helper.setBlock(POS, Blocks.RAIL);
            helper.setBlock(POS.above(), Blocks.OAK_FENCE);
            var chunk = level.getChunkAt(helper.absolutePos(POS));
            helper.assertFalse(WildWorld.touchesMineshaft(chunk), "The test chunk holds no mineshaft");
            helper.assertTrue(WildWorld.stripRails(chunk) >= 1, "Rails must be found");
            helper.assertBlockPresent(Blocks.AIR, POS);
            helper.assertBlockPresent(Blocks.OAK_FENCE, POS.above());
            helper.assertBlockPresent(Blocks.STONE, POS.below());
        } finally {
            reset(helper);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wildWorldPackEmptiesTheStructureSets(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        helper.assertTrue(server.getPackRepository().getSelectedIds().contains(CivModule.WILD_WORLD_PACK_ID),
                "The wild-world pack must be enabled by default: " + server.getPackRepository().getSelectedIds());
        var sets = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (String gone : List.of("villages", "pillager_outposts", "woodland_mansions", "shipwrecks", "buried_treasures",
                "ocean_ruins")) {
            var set = sets.get(ResourceLocation.withDefaultNamespace(gone));
            helper.assertTrue(set != null && set.structures().isEmpty(), "Structure set still generates: " + gone);
        }
        for (String kept : List.of("mineshafts", "strongholds", "desert_pyramids", "jungle_temples", "igloos",
                "ancient_cities", "trial_chambers", "ruined_portals", "nether_complexes", "end_cities", "swamp_huts")) {
            var set = sets.get(ResourceLocation.withDefaultNamespace(kept));
            helper.assertTrue(set != null && !set.structures().isEmpty(), "Structure set must remain: " + kept);
        }
        GameRules rules = helper.getLevel().getGameRules();
        helper.assertTrue(rules.getBoolean(CivModule.settlersRule()) && rules.getBoolean(CivModule.pollutionRule())
                && rules.getBoolean(CivModule.chronicPoisonRule()), "Rules that default to on");
        helper.assertFalse(rules.getBoolean(CivModule.torchBurnoutRule())
                || rules.getBoolean(CivModule.vanillaStructuresRule()) || rules.getBoolean(CivModule.civTeamScopeRule()),
                "Rules that default to off");
        helper.succeed();
    }

    private static void assertRecipesTakenOver(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        helper.assertTrue(DisabledRecipes.current().size() >= 26, "The disabled-recipe list was not read");
        for (ResourceLocation id : DisabledRecipes.current()) {
            helper.assertTrue(manager.byKey(id).isEmpty(), "Disabled recipe returned: " + id);
        }
        for (String name : List.of("iron_pickaxe", "iron_sword", "golden_helmet", "bucket", "shears", "anvil",
                "shield", "fire_charge")) {
            helper.assertTrue(DisabledRecipes.current().contains(ResourceLocation.withDefaultNamespace(name)),
                    "Not on the list: " + name);
        }
        for (String name : List.of("oak_planks", "stick", "chest", "oak_door", "torch", "enchanting_table", "diamond_pickaxe",
                "diamond_chestplate", "netherite_pickaxe_smithing", "smithing_table", "flint_and_steel",
                "bookshelf", "glass_bottle", "white_bed")) {
            helper.assertTrue(manager.byKey(ResourceLocation.withDefaultNamespace(name)).isPresent(),
                    "Recipe must remain: " + name);
        }
        for (String name : List.of("wooden_pickaxe", "wooden_axe", "stone_pickaxe", "stone_axe", "campfire", "furnace")) {
            helper.assertTrue(manager.byKey(ResourceLocation.withDefaultNamespace(name)).isEmpty(), "Overridden recipe returned: " + name);
        }
        helper.assertTrue(manager.getAllRecipesFor(RecipeType.SMELTING).isEmpty(), "Vanilla smelting bypass");
        helper.assertTrue(manager.byKey(ResourceLocation.fromNamespaceAndPath("trtr", "copper_pickaxe")).isPresent(),
                "The mod's own metal tools must remain craftable");
    }

    @GameTest(template = "empty", batch = "zz_reload_civ", timeoutTicks = 1200)
    public static void recipeTakeoverSurvivesReload(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var reloaded = server.reloadResources(server.getPackRepository().getSelectedIds());
        helper.succeedWhen(() -> {
            helper.assertTrue(reloaded.isDone(), "Waiting for resource reload");
            reloaded.join();
            assertRecipesTakenOver(helper);
        });
    }
}
