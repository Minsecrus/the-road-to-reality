package com.trtr.settler;

import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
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
    public static final DeferredBlock<MarketStallBlock> MARKET_STALL = TRTRBlocks.BLOCKS.register("market_stall",
            () -> new MarketStallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion()));

    public static final DeferredItem<BlockItem> STORAGE_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STORAGE_FLAG);
    public static final DeferredItem<BlockItem> GATHER_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(GATHER_FLAG);
    public static final DeferredItem<BlockItem> FIELD_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(FIELD_FLAG);
    public static final DeferredItem<BlockItem> FOREST_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(FOREST_FLAG);
    public static final DeferredItem<BlockItem> HEAP_FLAG_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(HEAP_FLAG);
    public static final DeferredItem<BlockItem> MARKET_STALL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MARKET_STALL);

    // ---- 物品
    /** 工牌：右键居民，再右键工位。 */
    public static final DeferredItem<WorkTagItem> WORK_TAG = TRTRItems.ITEMS.registerItem("work_tag", WorkTagItem::new);
    /** 配料单：记录一炉的操作序列，交给冶工重放。 */
    public static final DeferredItem<ChargeSheetItem> CHARGE_SHEET = TRTRItems.ITEMS.registerItem("charge_sheet",
            ChargeSheetItem::new, new Item.Properties().stacksTo(1));
    /** 订单：写着做什么产品，交给锻工、玻璃匠、机工。 */
    public static final DeferredItem<WorkOrderItem> WORK_ORDER = TRTRItems.ITEMS.registerItem("work_order",
            WorkOrderItem::new, new Item.Properties().stacksTo(1));
    /** 币：带成分，一枚 1 mol。 */
    public static final DeferredItem<CoinItem> COIN = TRTRItems.ITEMS.registerItem("coin", CoinItem::new);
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

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(EntityAttributeCreationEvent.class,
                event -> event.put(SETTLER.get(), SettlerEntity.createAttributes().build()));
        EconomyRoutes.registerDefaults(Economy.global());
        Professions.bootstrap();
        Compositions.registerDefault(SettlerModule::defaultComposition);
        KilnRecipes.register(new CoinMoldFiring());
        KilnRecipes.registerFiredListener(Mastery::onFired);
    }

    /** 没有成分组件的币按纯铜算。 */
    private static Mixture defaultComposition(ItemStack stack) {
        return stack.is(COIN.get()) ? Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, Coinage.COIN_MOL) : null;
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
