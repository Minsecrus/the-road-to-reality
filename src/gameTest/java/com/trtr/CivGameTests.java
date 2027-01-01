package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mojang.authlib.GameProfile;
import com.trtr.civ.CivModule;
import com.trtr.civ.CivSavedData;
import com.trtr.civ.Civilization;
import com.trtr.civ.CivilizationEvent;
import com.trtr.civ.DisabledRecipes;
import com.trtr.civ.Milestone;
import com.trtr.compat.CompatWorldModule;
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
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 世界模块接线测试（docs/021 一、二、六、七）。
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

    /** 回到新世界的状态：等级 0、不分队伍。 */
    private static void reset(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        rule(helper, CivModule.civTeamScopeRule(), true);
        for (String scope : new ArrayList<>(CivSavedData.get(server).ledger().snapshot().keySet())) {
            Civilization.set(server, scope, 0);
        }
        rule(helper, CivModule.civTeamScopeRule(), false);
        Civilization.set(server, CivLedger.SERVER, 0);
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

    private static boolean has(List<ItemStack> loot, Item item) {
        return loot.stream().anyMatch(stack -> stack.is(item));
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
    public static void vanillaMobLootAvailableAtLevelZero(GameTestHelper helper) {
        reset(helper);
        List<ItemStack> zombie = kills(helper, EntityType.ZOMBIE, 4000);
        for (Item item : List.of(Items.ROTTEN_FLESH, Items.IRON_INGOT, Items.CARROT, Items.POTATO)) {
            helper.assertTrue(has(zombie, item), "Missing zombie loot: " + item);
        }
        helper.assertTrue(has(kills(helper, EntityType.DROWNED, 1000), Items.COPPER_INGOT), "Drowned drop copper");
        helper.assertTrue(has(kills(helper, EntityType.IRON_GOLEM, 1), Items.IRON_INGOT), "Golems drop iron");
        helper.assertTrue(has(kills(helper, EntityType.ZOMBIFIED_PIGLIN, 100), Items.GOLD_NUGGET), "Piglins drop gold");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void naturalSpawnsKeepEquipmentDropChances(GameTestHelper helper) {
        reset(helper);
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(POS);
        for (var type : List.<EntityType<? extends Mob>>of(EntityType.WITCH, EntityType.PILLAGER, EntityType.WANDERING_TRADER,
                EntityType.TRADER_LLAMA, EntityType.IRON_GOLEM, EntityType.DROWNED)) {
            Mob mob = type.create(level);
            mob.setPos(Vec3.atCenterOf(pos));
            EventHooks.finalizeMobSpawn(mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null);
            if (type == EntityType.DROWNED) {
                mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.TRIDENT));
                mob.setDropChance(EquipmentSlot.MAINHAND, 0.5F);
            }
            try {
                helper.assertTrue(level.addFreshEntity(mob), "Natural spawn rejected: " + type);
                if (type == EntityType.DROWNED) {
                    var saved = mob.saveWithoutId(new CompoundTag());
                    helper.assertTrue(saved.getList("HandDropChances", net.minecraft.nbt.Tag.TAG_FLOAT).getFloat(0) == 0.5F,
                            "Drowned trident drop chance changed on spawn");
                }
            } finally {
                mob.discard();
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wildWorldIsOptional(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        var packs = server.getPackRepository();
        var wild = packs.getPack(CivModule.WILD_WORLD_PACK_ID);
        helper.assertTrue(wild != null && !wild.isRequired() && !wild.getPackSource().shouldAddAutomatically(),
                "Wild world must be available only by choice");
        // GameTestServer 显式勾选所有可用数据包，普通新世界按上面的默认值选择。
        boolean selected = packs.getSelectedIds().contains(CivModule.WILD_WORLD_PACK_ID);
        var sets = server.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        for (String name : List.of("villages", "pillager_outposts", "woodland_mansions", "shipwrecks", "buried_treasures",
                "ocean_ruins")) {
            var set = sets.get(ResourceLocation.withDefaultNamespace(name));
            helper.assertTrue(set != null && set.structures().isEmpty() == selected, "Unexpected structure set: " + name);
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
                || rules.getBoolean(CivModule.civTeamScopeRule()),
                "Rules that default to off");
        helper.succeed();
    }

    private static void assertRecipesTakenOver(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        for (ResourceLocation id : DisabledRecipes.current()) {
            helper.assertTrue(manager.byKey(id).isEmpty(), "Disabled recipe returned: " + id);
        }
        for (String name : List.of("iron_pickaxe", "iron_sword", "golden_helmet", "bucket", "shears", "anvil",
                "shield", "fire_charge", "wooden_pickaxe", "stone_axe", "campfire", "tnt", "bread", "bow", "arrow",
                "copper_ingot_from_smelting_raw_copper", "iron_ingot_from_blasting_deepslate_iron_ore",
                "gold_ingot_from_smelting_nether_gold_ore")) {
            helper.assertTrue(DisabledRecipes.current().contains(ResourceLocation.withDefaultNamespace(name)),
                    "Not on the list: " + name);
        }
        for (String name : List.of("oak_planks", "stick", "chest", "oak_door", "torch", "enchanting_table", "diamond_pickaxe",
                "diamond_chestplate", "netherite_pickaxe_smithing", "smithing_table", "flint_and_steel",
                "bookshelf", "glass_bottle", "white_bed", "furnace", "furnace_minecart", "stonecutter", "green_dye",
                "white_glazed_terracotta", "smooth_stone", "popped_chorus_fruit", "sponge", "dried_kelp_from_smoking",
                "diamond_from_blasting_diamond_ore", "iron_nugget_from_smelting", "netherite_scrap_from_blasting")) {
            helper.assertTrue(manager.byKey(ResourceLocation.withDefaultNamespace(name)).isPresent(),
                    "Recipe must remain: " + name);
        }
        // The KubeJS example intentionally reverses these three defaults.
        if (!ModList.get().isLoaded(CompatWorldModule.KUBEJS)) {
            for (String name : List.of("smoker", "blast_furnace")) {
                helper.assertTrue(manager.byKey(ResourceLocation.withDefaultNamespace(name)).isPresent(),
                        "Recipe must remain: " + name);
            }
            helper.assertTrue(DisabledRecipes.current().contains(ResourceLocation.withDefaultNamespace("spyglass")),
                    "The lens recipe replaces the amethyst spyglass");
        }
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
