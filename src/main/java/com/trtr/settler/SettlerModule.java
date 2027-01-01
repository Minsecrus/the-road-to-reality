package com.trtr.settler;

import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import com.trtr.process.Coinage;
import com.trtr.process.Economy;
import com.trtr.process.EconomyRoutes;
import com.trtr.process.KilnRules;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 移民与经济模块（docs/021 三、四、五；ADR-015）：聚落、居民、职业、配料单、行商、铸币。
 * 规则在 process.SettlerRules / Economy / Coinage / TradeRules / ChargeSheetRules。
 */
@Module
public final class SettlerModule {
    /** 实体类型没有共享的登记器，本模块自带一个。 */
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);

    /** 居民，行商也是它（{@link SettlerEntity#isTrader()}）。 */
    public static final DeferredHolder<EntityType<?>, EntityType<SettlerEntity>> SETTLER = ENTITIES.register("settler",
            () -> EntityType.Builder.<SettlerEntity>of(SettlerEntity::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F).eyeHeight(1.62F).clientTrackingRange(10).build("settler"));

    // ---- 旗：仓库旗标出公共仓库，其余四面是工位
    public static final DeferredBlock<FlagBlock> STORAGE_FLAG = flag("storage_flag");
    public static final DeferredBlock<FlagBlock> GATHER_FLAG = flag("gather_flag");
    public static final DeferredBlock<FlagBlock> FIELD_FLAG = flag("field_flag");
    public static final DeferredBlock<FlagBlock> FOREST_FLAG = flag("forest_flag");
    public static final DeferredBlock<FlagBlock> HEAP_FLAG = flag("heap_flag");
    /** 矿旗：插在工作面前，矿工沿旗面朝的方向掘进。 */
    public static final DeferredBlock<MineFlagBlock> MINE_FLAG = TRTRBlocks.BLOCKS.register("mine_flag",
            () -> new MineFlagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F).sound(SoundType.WOOD)
                    .noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)));
    /** 采石旗：石匠在旗周围劈层状岩、修石，并照图纸砌墙。 */
    public static final DeferredBlock<FlagBlock> QUARRY_FLAG = flag("quarry_flag");
    /** 路线旗：两面连成一条路线，车夫（旁边有系船柱则是船工）从一头运到另一头。 */
    public static final DeferredBlock<RouteFlagBlock> ROUTE_FLAG = TRTRBlocks.BLOCKS.register("route_flag",
            () -> new RouteFlagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.5F).sound(SoundType.WOOD)
                    .noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)));
    /** 系船柱：水边的码头；有它，路线旗是水路，行商的运费也低。 */
    public static final DeferredBlock<Block> MOORING_POST = TRTRBlocks.BLOCKS.register("mooring_post",
            () -> new PostBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion()));
    /** 料石：石匠用修好的方石砌的墙体。 */
    public static final DeferredBlock<Block> ASHLAR = TRTRBlocks.BLOCKS.registerSimpleBlock("ashlar",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    // ---- 道路（docs/021 五）：居民在上面走得快，行商的运费随路的等级下降
    public static final DeferredBlock<Block> PACKED_EARTH_ROAD = TRTRBlocks.BLOCKS.registerSimpleBlock("packed_earth_road",
            BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.8F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<Block> GRAVEL_ROAD = TRTRBlocks.BLOCKS.registerSimpleBlock("gravel_road",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.0F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<Block> STONE_SLAB_ROAD = TRTRBlocks.BLOCKS.registerSimpleBlock("stone_slab_road",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops());
    // ---- 聚落设施（docs/021 五）
    /** 水井：井口。正下方 {@link Facilities#WELL_DEPTH} 格内见水才算数。 */
    public static final DeferredBlock<Block> WELL = TRTRBlocks.BLOCKS.register("well",
            () -> new WellBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0F).sound(SoundType.STONE).noOcclusion()));
    /** 医馆牌、学堂牌：挂在带顶的屋里，那间屋就是医馆、学堂。 */
    public static final DeferredBlock<Block> INFIRMARY_SIGN = TRTRBlocks.BLOCKS.register("infirmary_sign",
            () -> new PostBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<Block> SCHOOL_SIGN = TRTRBlocks.BLOCKS.register("school_sign",
            () -> new PostBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<MarketStallBlock> MARKET_STALL = TRTRBlocks.BLOCKS.register("market_stall",
            () -> new MarketStallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion()));

    /** 值班钟：有人按时来打，钟四周的一大片区块就照常运转（{@link Watches}）。 */
    public static final DeferredBlock<WatchClockBlock> WATCHMAN_CLOCK = TRTRBlocks.BLOCKS.register("watchman_clock",
            () -> new WatchClockBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    /** 更鼓：没有黄铜以前的值班钟，管得近一些。 */
    public static final DeferredBlock<WatchDrumBlock> WATCH_DRUM = TRTRBlocks.BLOCKS.register("watch_drum",
            () -> new WatchDrumBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    /** 值班最远管四周各几个区块；0 关掉。 */
    public static final GameRules.Key<GameRules.IntegerValue> RULE_WATCH_RADIUS =
            GameRules.register("trtrWatchRadius", GameRules.Category.MISC, GameRules.IntegerValue.create(com.trtr.process.WatchRules.DEFAULT_RADIUS));

    public static final DeferredItem<BlockItem> STORAGE_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STORAGE_FLAG);
    public static final DeferredItem<BlockItem> GATHER_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(GATHER_FLAG);
    public static final DeferredItem<BlockItem> FIELD_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(FIELD_FLAG);
    public static final DeferredItem<BlockItem> FOREST_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(FOREST_FLAG);
    public static final DeferredItem<BlockItem> HEAP_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(HEAP_FLAG);
    public static final DeferredItem<BlockItem> MARKET_STALL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MARKET_STALL);
    public static final DeferredItem<BlockItem> MINE_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MINE_FLAG);
    public static final DeferredItem<BlockItem> QUARRY_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(QUARRY_FLAG);
    public static final DeferredItem<BlockItem> ROUTE_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(ROUTE_FLAG);
    public static final DeferredItem<BlockItem> MOORING_POST_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MOORING_POST);
    public static final DeferredItem<BlockItem> ASHLAR_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(ASHLAR);
    public static final DeferredItem<BlockItem> PACKED_EARTH_ROAD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(PACKED_EARTH_ROAD);
    public static final DeferredItem<BlockItem> GRAVEL_ROAD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(GRAVEL_ROAD);
    public static final DeferredItem<BlockItem> STONE_SLAB_ROAD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STONE_SLAB_ROAD);
    public static final DeferredItem<BlockItem> WELL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WELL);
    public static final DeferredItem<BlockItem> INFIRMARY_SIGN_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(INFIRMARY_SIGN);
    public static final DeferredItem<BlockItem> SCHOOL_SIGN_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SCHOOL_SIGN);
    public static final DeferredItem<BlockItem> WATCHMAN_CLOCK_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WATCHMAN_CLOCK);
    public static final DeferredItem<BlockItem> WATCH_DRUM_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WATCH_DRUM);

    /** 交易界面（行商、集市摊位）。 */
    public static final DeferredHolder<net.minecraft.world.inventory.MenuType<?>, net.minecraft.world.inventory.MenuType<TradeMenu>> TRADE_MENU =
            com.trtr.TRTRMenus.MENUS.register("trade", () -> new net.minecraft.world.inventory.MenuType<>(TradeMenu::new,
                    net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS));

    // ---- 物品
    /** 工牌：右键居民，再右键工位。 */
    public static final DeferredItem<WorkTagItem> WORK_TAG = TRTRItems.ITEMS.registerItem("work_tag", WorkTagItem::new);
    /** 配料单：记录一炉的操作序列，交给冶工重放。 */
    public static final DeferredItem<ChargeSheetItem> CHARGE_SHEET = TRTRItems.ITEMS.registerItem("charge_sheet",
            ChargeSheetItem::new, new Item.Properties().stacksTo(1));
    /** 订单：写着做什么产品，交给锻工、玻璃匠、机工。 */
    public static final DeferredItem<WorkOrderItem> WORK_ORDER = TRTRItems.ITEMS.registerItem("work_order",
            WorkOrderItem::new, new Item.Properties().stacksTo(1));
    /** 图纸：一道墙的两端和高度，交给石匠。 */
    public static final DeferredItem<BlueprintItem> BLUEPRINT = TRTRItems.ITEMS.registerItem("blueprint",
            BlueprintItem::new, new Item.Properties().stacksTo(1));
    /** 常备牌：什么东西、常备几件，挂在仓库旗上。 */
    public static final DeferredItem<StockCardItem> STOCK_CARD = TRTRItems.ITEMS.registerItem("stock_card", StockCardItem::new, new Item.Properties().stacksTo(16));
    /** 供货合同：邻镇写的单子。 */
    public static final DeferredItem<ContractItem> SUPPLY_CONTRACT = TRTRItems.ITEMS.registerItem("supply_contract", ContractItem::new, new Item.Properties().stacksTo(1));
    /** 铜环：铸币以前找零用的小钱。 */
    public static final DeferredItem<Item> COPPER_RING = TRTRItems.ITEMS.registerItem("copper_ring", Item::new);
    /** 币：带成分，一枚 1 mol。 */
    public static final DeferredItem<CoinItem> COIN = TRTRItems.ITEMS.registerItem("coin", CoinItem::new);
    /** 墨锭：烟炱和骨胶捏成，抄书人用（docs/048）。 */
    public static final DeferredItem<Item> INK_STICK = TRTRItems.ITEMS.registerItem("ink_stick", Item::new);
    public static final DeferredItem<Item> RAW_COIN_MOLD = TRTRItems.ITEMS.registerItem("raw_coin_mold", Item::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> COIN_MOLD = TRTRItems.ITEMS.registerItem("coin_mold", Item::new,
            new Item.Properties().durability(TRTRItems.CastShape.MOLD_USES));

    // ---- 组件
    /** 工牌上写着的居民。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<UUID>> SETTLER_REF =
            TRTRComponents.COMPONENTS.registerComponentType("settler_ref",
                    builder -> builder.persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC));
    /** 配料单的内容。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChargeSheet>> SHEET =
            TRTRComponents.COMPONENTS.registerComponentType("charge_sheet",
                    builder -> builder.persistent(ChargeSheet.CODEC).networkSynchronized(ChargeSheet.STREAM_CODEC));

    /** 订单上的产品 id。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> ORDER =
            TRTRComponents.COMPONENTS.registerComponentType("work_order", builder -> builder
                    .persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    /** 常备牌上写的。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StockCardItem.Written>> WRITTEN =
            TRTRComponents.COMPONENTS.registerComponentType("stock_card", builder -> builder
                    .persistent(StockCardItem.Written.CODEC).networkSynchronized(StockCardItem.Written.STREAM_CODEC));
    /** 供货合同上写的。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ContractItem.Paper>> CONTRACT =
            TRTRComponents.COMPONENTS.registerComponentType("supply_contract", builder -> builder
                    .persistent(ContractItem.Paper.CODEC).networkSynchronized(ContractItem.Paper.STREAM_CODEC));
    /** 图纸上的墙。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlueprintItem.Wall>> WALL_PLAN =
            TRTRComponents.COMPONENTS.registerComponentType("wall_plan", builder -> builder
                    .persistent(BlueprintItem.Wall.CODEC).networkSynchronized(BlueprintItem.Wall.STREAM_CODEC));
    /** 还没放下的路线旗记着的另一头。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.core.BlockPos>> ROUTE_END =
            TRTRComponents.COMPONENTS.registerComponentType("route_end", builder -> builder
                    .persistent(net.minecraft.core.BlockPos.CODEC).networkSynchronized(net.minecraft.core.BlockPos.STREAM_CODEC));

    // ---- 标签：需求和职业读它们，别的模块往里加自己的物品
    public static final TagKey<Item> SALT = itemTag("settler/salt");
    public static final TagKey<Item> CLOTHING = itemTag("settler/clothing");
    public static final TagKey<Item> POTTERY = itemTag("settler/pottery");
    /** 陶工会装进窑的生坯。 */
    public static final TagKey<Item> POTTER_WARE = itemTag("settler/potter_ware");
    /** 采集者挖走并收下掉落物的方块。 */
    public static final TagKey<Block> GATHERABLE = blockTag("settler/gatherable");
    /** 采集者割下来得植物纤维的植物。 */
    public static final TagKey<Block> FIBRE_PLANTS = blockTag("settler/fibre_plants");

    /** 道路的三个等级：夯土、碎石、石板。别的模组的路面加进对应的标签。 */
    public static final TagKey<Block> ROAD_EARTH = blockTag("settler/road/earth");
    public static final TagKey<Block> ROAD_GRAVEL = blockTag("settler/road/gravel");
    public static final TagKey<Block> ROAD_PAVED = blockTag("settler/road/paved");
    /** 算作围墙的方块（安全需求）。 */
    public static final TagKey<Block> WALLS = blockTag("settler/walls");
    /** 找零用的小钱（盐、布、铜环）：行商和集市按价值收付。 */
    public static final TagKey<Item> SMALL_CHANGE = itemTag("settler/small_change");
    /** 不上市的物品（创造模式的工具、纯技术性的物品）：价值清点时跳过。 */
    public static final TagKey<Item> NOT_TRADEABLE = itemTag("settler/not_tradeable");
    /** 只靠成分区分的通用物品（矿块、金属粒、晶体、渣……）：空的不值钱，带成分的按成分算。 */
    public static final TagKey<Item> PRICED_BY_CONTENTS = itemTag("settler/priced_by_contents");

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class,
                event -> event.put(SETTLER.get(), SettlerEntity.createAttributes().build()));
        modBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, ScribeDesk::register);
        EconomyRoutes.registerDefaults(Economy.global());
        Professions.bootstrap();
        Compositions.registerDefault(SettlerModule::defaultComposition);
        // 币范不认金属：坩埚里是银就浇银币，是金就浇金币，币值按各自的锭算。
        Coinage.registerMetal(com.trtr.chem.ElectricSubstances.SILVER, "trtr:silver_ingot");
        Coinage.registerMetal(com.trtr.chem.ElectricSubstances.GOLD, "minecraft:gold_ingot");
        KilnRecipes.register(new CoinMoldFiring());
        KilnRecipes.registerFiredListener(Mastery::onFired);
    }

    /** 没有成分组件的币和没有记录的铜锭一样。 */
    private static Mixture defaultComposition(ItemStack stack) {
        return stack.is(COIN.get()) ? com.trtr.component.Compositions.plainCopper(Coinage.COIN_MOL) : null;
    }

    /** 币范生坯和别的范一样，到陶器温度就烧成。 */
    private static final class CoinMoldFiring implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(RAW_COIN_MOLD.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW ? null
                    : new ItemStack(COIN_MOLD.get(), stack.getCount());
        }
    }

    private static DeferredBlock<FlagBlock> flag(String name) {
        return TRTRBlocks.BLOCKS.register(name, () -> new FlagBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                .strength(0.5F).sound(SoundType.WOOD).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)));
    }

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private SettlerModule() {}
}
