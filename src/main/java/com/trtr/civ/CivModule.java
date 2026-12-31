package com.trtr.civ;

import com.mojang.serialization.MapCodec;
import com.trtr.process.CivLedger;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.TRTRLootModifiers;
import com.trtr.module.Module;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 世界模块（docs/021 一、二、六、七；009；ADR-008、014、015）：文明等级，以及"世界不超过玩家科技"的各条规则——
 * 结构、战利品、生物掉落与生成、原版金属配方。移民、职业、行商、经济不在这里。
 */
@Module
public final class CivModule {
    // ---- 前人遗物（等级 0 的战利品）
    public static final DeferredItem<Item> STONE_BEAD = TRTRItems.ITEMS.registerItem("stone_bead", Item::new);
    public static final DeferredItem<Item> POTSHERD = TRTRItems.ITEMS.registerItem("potsherd", Item::new);
    public static final DeferredItem<Item> OCHRE = TRTRItems.ITEMS.registerItem("ochre", Item::new);

    // ---- 里程碑判据用的物品标签，别的模块往里加自己的物品
    /** 烧成的陶器：玩家拿到任何一件即达成"定居"。 */
    public static final TagKey<Item> FIRED_POTTERY = itemTag("civ/fired_pottery");
    /** 铜工具与铜工具头：拿到任何一件即达成"铜器"。 */
    public static final TagKey<Item> COPPER_TOOLS = itemTag("civ/copper_tools");
    /** 可能是青铜的铸件：成分里 Sn ≥ 5%（原子百分比）即达成"青铜"。 */
    public static final TagKey<Item> BRONZE_CASTINGS = itemTag("civ/bronze_castings");

    // ---- 战利品禁入标签
    /** 任何等级都不出现在战利品里的物品。 */
    public static final TagKey<Item> BANNED_ALWAYS = itemTag("banned_loot/always");
    /** 僵尸一族的作物掉落（胡萝卜、土豆）：作物只来自遗迹和野生植株。 */
    public static final TagKey<Item> BANNED_MOB_CROPS = itemTag("banned_loot/mob_crops");
    /** 文明等级低于 {@code level} 时从战利品里剔除的物品；level 从 1 起。 */
    public static TagKey<Item> bannedUntil(int level) {
        return BANNED_UNTIL[level - 1];
    }

    private static final TagKey<Item>[] BANNED_UNTIL = bannedUntilTags();

    /** 不自然生成的生物：掠夺者、女巫、流浪商人及其羊驼、铁傀儡。 */
    public static final TagKey<EntityType<?>> NO_NATURAL_SPAWN = TagKey.create(Registries.ENTITY_TYPE, id("no_natural_spawn"));

    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<BannedLootModifier>> BANNED_LOOT =
            TRTRLootModifiers.SERIALIZERS.register("banned_loot", () -> BannedLootModifier.CODEC);
    public static final DeferredHolder<MapCodec<? extends IGlobalLootModifier>, MapCodec<RelicLootModifier>> RELIC_LOOT =
            TRTRLootModifiers.SERIALIZERS.register("relic_loot", () -> RelicLootModifier.CODEC);

    /** 内置数据包：结构集覆盖与生成表删除。这些在世界加载时就定了，规则开关管不到，所以单独成包可以停用。 */
    public static final ResourceLocation WILD_WORLD_PACK = id("datapacks/wild_world");
    public static final String WILD_WORLD_PACK_ID = "mod/" + WILD_WORLD_PACK;

    // ---- 游戏规则（docs/021 七）。在公共初始化阶段登记。
    private static GameRules.Key<GameRules.BooleanValue> settlers;
    private static GameRules.Key<GameRules.BooleanValue> pollution;
    private static GameRules.Key<GameRules.BooleanValue> chronicPoison;
    private static GameRules.Key<GameRules.BooleanValue> torchBurnout;
    private static GameRules.Key<GameRules.BooleanValue> vanillaStructures;
    private static GameRules.Key<GameRules.BooleanValue> civTeamScope;

    /** trtrSettlers（默认开）：关闭后没有移民和行商。 */
    public static GameRules.Key<GameRules.BooleanValue> settlersRule() {
        return settlers;
    }

    /** trtrPollution（默认开）：关闭后没有环境后果。 */
    public static GameRules.Key<GameRules.BooleanValue> pollutionRule() {
        return pollution;
    }

    /** trtrChronicPoison（默认开）：关闭后没有铅、汞、砷负荷。 */
    public static GameRules.Key<GameRules.BooleanValue> chronicPoisonRule() {
        return chronicPoison;
    }

    /** trtrTorchBurnout（默认关）：开启后火把会燃尽。 */
    public static GameRules.Key<GameRules.BooleanValue> torchBurnoutRule() {
        return torchBurnout;
    }

    /** trtrVanillaStructures（默认关）：开启后本模块对战利品、生物、废弃矿井的限制不再生效。 */
    public static GameRules.Key<GameRules.BooleanValue> vanillaStructuresRule() {
        return vanillaStructures;
    }

    /** trtrCivTeamScope（默认关）：开启后文明等级按原版队伍分别记。 */
    public static GameRules.Key<GameRules.BooleanValue> civTeamScopeRule() {
        return civTeamScope;
    }

    /** 这个世界是否恢复了原版的结构内容（规则 trtrVanillaStructures）。 */
    public static boolean vanillaWorld(Level level) {
        return vanillaStructures != null && level.getGameRules().getBoolean(vanillaStructures);
    }

    public static boolean teamScoped(MinecraftServer server) {
        return civTeamScope != null && server.getGameRules().getBoolean(civTeamScope);
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            settlers = GameRules.register("trtrSettlers", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
            pollution = GameRules.register("trtrPollution", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
            chronicPoison = GameRules.register("trtrChronicPoison", GameRules.Category.PLAYER,
                    GameRules.BooleanValue.create(true));
            torchBurnout = GameRules.register("trtrTorchBurnout", GameRules.Category.MISC,
                    GameRules.BooleanValue.create(false));
            vanillaStructures = GameRules.register("trtrVanillaStructures", GameRules.Category.MISC,
                    GameRules.BooleanValue.create(false));
            civTeamScope = GameRules.register("trtrCivTeamScope", GameRules.Category.MISC,
                    GameRules.BooleanValue.create(false));
        }));
        modBus.addListener(AddPackFindersEvent.class, event -> event.addPackFinders(WILD_WORLD_PACK, PackType.SERVER_DATA,
                Component.literal("TRTR: wild world"), PackSource.BUILT_IN, false, Pack.Position.TOP));
    }

    @SuppressWarnings("unchecked")
    private static TagKey<Item>[] bannedUntilTags() {
        TagKey<Item>[] tags = new TagKey[CivLedger.MAX_LEVEL];
        for (int level = 1; level <= tags.length; level++) {
            tags[level - 1] = itemTag("banned_loot/until_level_" + level);
        }
        return tags;
    }

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, id(path));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private CivModule() {}
}
