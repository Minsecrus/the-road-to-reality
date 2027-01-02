package com.trtr.life;

import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.process.Freshness;
import com.trtr.process.KilnRules;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.process.StoneAge;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 生活、农业与石器时代的补全（docs/020）。四层：石器补全、食物、农业、衣与制革纺织油脂。
 * 数值规则在 com.trtr.process（StoneAge、Freshness、SoilRules、CropNeeds、DietRules、TanningRules、ProtectionRules）。
 */
@Module
public final class LifeModule {
    private static final DeferredRegister.Items I = TRTRItems.ITEMS;
    private static final DeferredRegister.Blocks B = TRTRBlocks.BLOCKS;

    // ================= 一、石器时代补全 =================
    public static final DeferredItem<Item> SINEW = item("sinew");
    public static final DeferredItem<Item> HORN = item("horn");
    public static final DeferredItem<Item> BARK = item("bark");
    public static final DeferredItem<Item> RESIN = item("resin");
    public static final DeferredItem<Item> OCHRE = com.trtr.civ.CivModule.OCHRE;
    public static final DeferredItem<Item> WITHE = item("withe");
    public static final DeferredItem<Item> CHARCOAL_POWDER = item("charcoal_powder");
    public static final DeferredItem<Item> PITCH_GLUE = item("pitch_glue");
    public static final DeferredItem<Item> SPEAR_POINT = item("spear_point");
    public static final DeferredItem<Item> ARROWHEAD = item("arrowhead");
    public static final DeferredItem<Item> SPEAR_THROWER = I.registerItem("spear_thrower", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> HOT_STONE = I.registerItem("hot_stone", Item::new, new Item.Properties().stacksTo(1));

    public static final DeferredItem<LifeItems.HandAxeItem> HAND_AXE = I.register("hand_axe",
            () -> new LifeItems.HandAxeItem(new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.HAND_AXE_TIER, 3.0F, -3.0F))));
    public static final DeferredItem<Item> FLINT_SCRAPER = I.registerItem("flint_scraper", LifeItems.PlainTool::new,
            new Item.Properties().durability(64));
    public static final DeferredItem<LifeItems.SpearItem> FLINT_SPEAR = I.register("flint_spear",
            () -> new LifeItems.SpearItem(new Item.Properties()
                    .attributes(LifeFinal.withReach(SwordItem.createAttributes(LifeItems.SPEAR_TIER, 4, -2.6F), LifeFinal.SPEAR_REACH))));
    public static final DeferredItem<LifeItems.RoughStoneAxeItem> ROUGH_STONE_AXE = I.register("rough_stone_axe",
            () -> new LifeItems.RoughStoneAxeItem(new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.ROUGH_STONE_TIER, 5.0F, -3.2F))));
    public static final DeferredItem<LifeItems.StoneAxeItem> GROUND_STONE_AXE = I.register("ground_stone_axe",
            () -> new LifeItems.StoneAxeItem(LifeItems.GROUND_STONE_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.GROUND_STONE_TIER, 6.0F, -3.1F))));
    public static final DeferredItem<LifeItems.NeedleItem> BONE_NEEDLE = I.registerItem("bone_needle", LifeItems.NeedleItem::new,
            new Item.Properties().durability(32));
    public static final DeferredItem<LifeItems.DiggingStickItem> DIGGING_STICK = I.register("digging_stick",
            () -> new LifeItems.DiggingStickItem(new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.DIGGING_STICK_TIER, 0.5F, -3.0F))));
    public static final DeferredItem<LifeItems.WaterVesselItem> WATER_SKIN = I.register("water_skin",
            () -> new LifeItems.WaterVesselItem(new Item.Properties().stacksTo(1), 1000));
    public static final DeferredItem<LifeItems.WaterVesselItem> GOURD = I.register("gourd",
            () -> new LifeItems.WaterVesselItem(new Item.Properties().stacksTo(16), 500));
    public static final DeferredItem<LifeItems.EmberJarItem> EMBER_JAR = I.registerItem("ember_jar", LifeItems.EmberJarItem::new,
            new Item.Properties().stacksTo(1));

    public static final DeferredBlock<LifeBlocks.TappedLogBlock> TAPPED_LOG = B.register("tapped_spruce_log",
            () -> new LifeBlocks.TappedLogBlock(wood(2.0F)));
    public static final DeferredBlock<LifeBlocks.QuernBlock> QUERN = B.register("quern",
            () -> new LifeBlocks.QuernBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5F)
                    .sound(SoundType.STONE).noOcclusion()));
    public static final DeferredBlock<LifeBlocks.StorageBlock> BARK_BOX = B.register("bark_box",
            () -> new LifeBlocks.StorageBlock(wood(0.6F).noOcclusion(), 5));
    public static final DeferredBlock<LifeBlocks.StorageBlock> WICKER_BASKET = B.register("wicker_basket",
            () -> new LifeBlocks.StorageBlock(wood(0.6F).noOcclusion(), 9));
    public static final DeferredBlock<LifeBlocks.BoilingPitBlock> BOILING_PIT = B.register("boiling_pit",
            () -> new LifeBlocks.BoilingPitBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.6F)
                    .sound(SoundType.GRAVEL).noOcclusion()));
    public static final DeferredBlock<LifeBlocks.LeanToBlock> LEAN_TO = B.register("lean_to",
            () -> new LifeBlocks.LeanToBlock(wood(0.8F).noOcclusion().forceSolidOn()));
    public static final DeferredBlock<LifeBlocks.GrassBedBlock> GRASS_BED = B.register("grass_bed",
            () -> new LifeBlocks.GrassBedBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.3F)
                    .sound(SoundType.GRASS).noOcclusion().pushReaction(PushReaction.DESTROY)));

    // ================= 二、食物 =================
    /** 盐：腌肉、白鞣；别的模块（盐矿、氯碱）直接用这个物品。 */
    public static final DeferredItem<Item> SALT = item("salt");
    public static final DeferredItem<Item> DRIED_MEAT = food("dried_meat", 5, 0.6F);
    public static final DeferredItem<Item> SMOKED_MEAT = food("smoked_meat", 6, 0.7F);
    public static final DeferredItem<Item> SALTED_MEAT = food("salted_meat", 5, 0.6F);
    public static final DeferredItem<Item> FLOUR = item("flour");
    public static final DeferredItem<Item> STEW = I.registerItem("stew", LifeItems.BowlFoodItem::new,
            new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.9F).build()));
    public static final DeferredItem<Item> PORRIDGE = I.registerItem("porridge", LifeItems.BowlFoodItem::new,
            new Item.Properties().stacksTo(16).food(new FoodProperties.Builder().nutrition(6).saturationModifier(0.8F).build()));
    /** 一件面粉（0.27 kg）蒸一个，四百克上下，一千千卡：两点饱食。 */
    public static final DeferredItem<Item> STEAMED_BUN = food("steamed_bun", 2, 0.6F);
    public static final DeferredItem<Item> RAW_CLAY_POT = I.registerItem("raw_clay_pot", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> BRINE_POT = I.registerItem("brine_pot", LifeItems.BrinePotItem::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> RAW_STEAMER = I.registerItem("raw_steamer", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> STEAMER = I.registerItem("steamer", Item::new, new Item.Properties().stacksTo(16));
    /** 草木灰：补钾，略带碱性。烤炉每烤一炉出一份；别的炉窑模块也可以产出它。 */
    public static final DeferredItem<Item> WOOD_ASH = com.trtr.lime.LimeModule.WOOD_ASH;

    public static final DeferredBlock<LifeBlocks.MeatRackBlock> MEAT_RACK = B.register("meat_rack",
            () -> new LifeBlocks.MeatRackBlock(wood(1.0F).noOcclusion()));
    public static final DeferredBlock<LifeBlocks.PotBlock> CLAY_POT = B.register("clay_pot",
            () -> new LifeBlocks.PotBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.8F)
                    .sound(SoundType.DECORATED_POT).noOcclusion()));
    public static final DeferredBlock<LifeBlocks.BrickOvenBlock> BRICK_OVEN = B.register("brick_oven",
            () -> new LifeBlocks.BrickOvenBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.0F)
                    .sound(SoundType.STONE).noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));

    // ================= 三、农业 =================
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> BARLEY_CROP = crop("barley", () -> LifeModule.BARLEY.get());
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> BEAN_CROP = crop("bean", () -> LifeModule.BEAN.get());
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> FLAX_CROP = crop("flax", () -> LifeModule.FLAX_SEEDS.get());
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> HEMP_CROP = crop("hemp", () -> LifeModule.HEMP_SEEDS.get());
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> GOURD_CROP = crop("gourd_vine", () -> LifeModule.GOURD_SEEDS.get());

    public static final DeferredItem<Item> BARLEY = I.register("barley",
            () -> new ItemNameBlockItem(BARLEY_CROP.get(), new Item.Properties()));
    public static final DeferredItem<Item> BEAN = I.register("bean",
            () -> new ItemNameBlockItem(BEAN_CROP.get(), new Item.Properties()
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.4F).build())));
    public static final DeferredItem<Item> FLAX_SEEDS = I.register("flax_seeds",
            () -> new ItemNameBlockItem(FLAX_CROP.get(), new Item.Properties()));
    public static final DeferredItem<Item> HEMP_SEEDS = I.register("hemp_seeds",
            () -> new ItemNameBlockItem(HEMP_CROP.get(), new Item.Properties()));
    public static final DeferredItem<Item> GOURD_SEEDS = I.register("gourd_seeds",
            () -> new ItemNameBlockItem(GOURD_CROP.get(), new Item.Properties()));
    public static final DeferredItem<Item> FLAX_FIBER = item("flax_fiber");
    public static final DeferredItem<Item> HEMP_FIBER = item("hemp_fiber");

    public static final DeferredItem<Item> MANURE = item("manure");
    public static final DeferredItem<Item> RIVER_MUD = item("river_mud");
    /** 农用石灰：磨细的方解石。 */
    public static final DeferredItem<Item> AGRICULTURAL_LIME = item("agricultural_lime");
    public static final DeferredItem<Item> GYPSUM_POWDER = item("gypsum_powder");
    /** 后期肥料：本模块只登记物品和施肥效果，产出归化工模块。 */
    public static final DeferredItem<Item> SUPERPHOSPHATE = item("superphosphate");
    public static final DeferredItem<Item> AMMONIUM_SULFATE = item("ammonium_sulfate");
    public static final DeferredItem<Item> POTASH_FERTILIZER = item("potash_fertilizer");
    public static final DeferredItem<Item> NITRE_FERTILIZER = item("nitre_fertilizer");
    public static final DeferredItem<Item> THOMAS_PHOSPHATE = item("thomas_phosphate");

    public static final DeferredItem<LifeItems.PloughItem> WOODEN_PLOUGH = I.registerItem("wooden_plough", LifeItems.PloughItem::new,
            new Item.Properties().durability(96));
    public static final DeferredItem<LifeItems.SickleItem> FLINT_SICKLE = I.register("flint_sickle",
            () -> new LifeItems.SickleItem(new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.SICKLE_TIER, 1.0F, -2.0F))));

    public static final DeferredBlock<LifeBlocks.PenBlock> MANURE_PEN = B.register("manure_pen",
            () -> new LifeBlocks.PenBlock(wood(1.0F).noOcclusion()));
    public static final DeferredBlock<HeatingPipe> HEATING_PIPE = B.register("heating_pipe", () -> new HeatingPipe(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<HayBaleBlock> HAY_BALE = B.register("hay_bale", () -> new HayBaleBlock(hay()));
    /** 发霉的草捆：不能喂了，沤肥、盖地还行，里面的养分一点不少。 */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> MOULDY_HAY = B.register("mouldy_hay",
            () -> new net.minecraft.world.level.block.RotatedPillarBlock(hay()));
    public static final DeferredBlock<LatrineBlock> LATRINE = B.register("latrine", () -> new LatrineBlock(wood(1.0F).noOcclusion()));

    // ================= 四、衣、制革、纺织、油脂 =================
    public static final DeferredItem<LifeItems.GearItem> LEATHER_APRON = gear("leather_apron", EquipmentSlot.LEGS, Gear.APRON, 80);
    public static final DeferredItem<LifeItems.GearItem> LEATHER_GLOVES = gear("leather_gloves", EquipmentSlot.CHEST, Gear.GLOVES, 80);
    public static final DeferredItem<LifeItems.GearItem> THICK_BOOTS = gear("thick_boots", EquipmentSlot.FEET, Gear.BOOTS, 80);
    public static final DeferredItem<LifeItems.GearItem> STRAW_HAT = gear("straw_hat", EquipmentSlot.HEAD, Gear.HAT, 40);
    public static final DeferredItem<LifeItems.GearItem> CLOTH_MASK = gear("cloth_mask", EquipmentSlot.HEAD, Gear.MASK, 40);

    public static final DeferredItem<Item> LIMED_HIDE = item("limed_hide");
    public static final DeferredItem<Item> DELIMED_HIDE = item("delimed_hide");
    /** 鞣制革：传动皮带等要求鞣制革的地方用它。 */
    public static final DeferredItem<Item> TANNED_LEATHER = item("tanned_leather");
    public static final DeferredItem<Item> TAWED_LEATHER = item("tawed_leather");
    /** 明矾：白鞣用。化工模块产出明矾后直接给这个物品。 */
    public static final DeferredItem<Item> ALUM = item("alum");

    public static final DeferredItem<LifeItems.SpindleItem> SPINDLE = I.registerItem("spindle", LifeItems.SpindleItem::new,
            new Item.Properties().durability(128));
    public static final DeferredItem<Item> THREAD = item("thread");
    public static final DeferredItem<Item> CLOTH = item("cloth");
    /** 滤布：过滤、压滤、布袋除尘的消耗品。 */
    public static final DeferredItem<Item> FILTER_CLOTH = item("filter_cloth");

    public static final DeferredItem<Item> RAW_FAT = item("raw_fat");
    /** 动物脂：油灯、蜡烛；淬火油、润滑由别的模块取用。 */
    public static final DeferredItem<Item> TALLOW = item("tallow");
    public static final DeferredItem<Item> PLANT_OIL = item("plant_oil");
    public static final DeferredItem<Item> RAW_OIL_LAMP = I.registerItem("raw_oil_lamp", Item::new, new Item.Properties().stacksTo(16));

    public static final DeferredBlock<LifeBlocks.TanningPitBlock> TANNING_PIT = B.register("tanning_pit",
            () -> new LifeBlocks.TanningPitBlock(wood(1.5F).noOcclusion()));
    public static final DeferredBlock<LifeBlocks.BatchBlock> HAND_LOOM = B.register("hand_loom",
            () -> new LifeBlocks.BatchBlock(wood(1.0F).noOcclusion(), Block.box(0, 0, 6, 16, 16, 10), () -> THREAD.get(), () -> new ItemStack(CLOTH.get())));
    public static final DeferredBlock<LifeBlocks.BatchBlock> OIL_PRESS = B.register("oil_press",
            () -> new LifeBlocks.BatchBlock(wood(1.5F).noOcclusion(), Block.box(0, 0, 3, 16, 14, 13), () -> FLAX_SEEDS.get(), () -> new ItemStack(PLANT_OIL.get())));
    public static final DeferredBlock<LifeBlocks.OilLampBlock> OIL_LAMP = B.register("oil_lamp",
            () -> new LifeBlocks.OilLampBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.3F)
                    .sound(SoundType.DECORATED_POT).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));
    public static final DeferredBlock<LifeBlocks.SmallBlock> TALLOW_CANDLE = B.register("tallow_candle",
            () -> new LifeBlocks.SmallBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.1F)
                    .sound(SoundType.CANDLE).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> 10), Block.box(5, 0, 5, 11, 9, 11)));

    // —— 方块物品 ——
    public static final DeferredItem<BlockItem> QUERN_ITEM = I.registerSimpleBlockItem(QUERN);
    public static final DeferredItem<BlockItem> BARK_BOX_ITEM = I.registerSimpleBlockItem(BARK_BOX);
    public static final DeferredItem<BlockItem> WICKER_BASKET_ITEM = I.registerSimpleBlockItem(WICKER_BASKET);
    public static final DeferredItem<BlockItem> BOILING_PIT_ITEM = I.registerSimpleBlockItem(BOILING_PIT);
    public static final DeferredItem<BlockItem> LEAN_TO_ITEM = I.registerSimpleBlockItem(LEAN_TO);
    public static final DeferredItem<BlockItem> GRASS_BED_ITEM = I.registerSimpleBlockItem(GRASS_BED);
    public static final DeferredItem<BlockItem> MEAT_RACK_ITEM = I.registerSimpleBlockItem(MEAT_RACK);
    public static final DeferredItem<LifeItems.ClayPotItem> CLAY_POT_ITEM = I.register("clay_pot",
            () -> new LifeItems.ClayPotItem(CLAY_POT.get(), new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BlockItem> BRICK_OVEN_ITEM = I.registerSimpleBlockItem(BRICK_OVEN);
    public static final DeferredItem<BlockItem> MANURE_PEN_ITEM = I.registerSimpleBlockItem(MANURE_PEN);
    public static final DeferredItem<BlockItem> HEATING_PIPE_ITEM = I.registerSimpleBlockItem(HEATING_PIPE);
    public static final DeferredItem<BlockItem> HAY_BALE_ITEM = I.registerSimpleBlockItem(HAY_BALE);
    public static final DeferredItem<BlockItem> MOULDY_HAY_ITEM = I.registerSimpleBlockItem(MOULDY_HAY);
    public static final DeferredItem<BlockItem> LATRINE_ITEM = I.registerSimpleBlockItem(LATRINE);
    public static final DeferredItem<BlockItem> TANNING_PIT_ITEM = I.registerSimpleBlockItem(TANNING_PIT);
    public static final DeferredItem<BlockItem> HAND_LOOM_ITEM = I.registerSimpleBlockItem(HAND_LOOM);
    public static final DeferredItem<BlockItem> OIL_PRESS_ITEM = I.registerSimpleBlockItem(OIL_PRESS);
    public static final DeferredItem<BlockItem> OIL_LAMP_ITEM = I.registerSimpleBlockItem(OIL_LAMP);
    public static final DeferredItem<BlockItem> TALLOW_CANDLE_ITEM = I.registerSimpleBlockItem(TALLOW_CANDLE);

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LifeBlockEntities.StorageBlockEntity>> STORAGE =
            TRTRBlockEntities.TYPES.register("life_storage", () -> BlockEntityType.Builder
                    .of(LifeBlockEntities.StorageBlockEntity::new, BARK_BOX.get(), WICKER_BASKET.get(), LifeGaps.ICE_BOX.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LifeBlockEntities.VatBlockEntity>> VAT =
            TRTRBlockEntities.TYPES.register("life_vat", () -> BlockEntityType.Builder
                    .of(LifeBlockEntities.VatBlockEntity::new, CLAY_POT.get(), TANNING_PIT.get(), MANURE_PEN.get(), MEAT_RACK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeatingPipe.Entity>> HEATING_PIPE_ENTITY =
            TRTRBlockEntities.TYPES.register("heating_pipe", () -> BlockEntityType.Builder.of(HeatingPipe.Entity::new, HEATING_PIPE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LatrineBlock.Pit>> LATRINE_PIT =
            TRTRBlockEntities.TYPES.register("latrine", () -> BlockEntityType.Builder.of(LatrineBlock.Pit::new, LATRINE.get()).build(null));
    /** 粪槽自己的账；旧存档里的粪槽还是 life_vat，读进来以后换（{@link LifeBlocks.PenBlock#pen}）。 */
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PenBlockEntity>> PEN =
            TRTRBlockEntities.TYPES.register("manure_pen", () -> BlockEntityType.Builder.of(PenBlockEntity::new, MANURE_PEN.get()).build(null));

    // —— 数据组件 ——
    /** 食物制作日（docs/023 trtr:made_day）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> MADE_DAY =
            TRTRComponents.COMPONENTS.registerComponentType("made_day",
                    builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    /** 皮囊、葫芦里的水，mB。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> WATER =
            TRTRComponents.COMPONENTS.registerComponentType("vessel_water",
                    builder -> builder.persistent(Codec.intRange(0, 1000)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 种子的品种（{@link com.trtr.process.Strain#code}）；寻常的种子没有，所以照样叠在一起。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> STRAIN =
            TRTRComponents.COMPONENTS.registerComponentType("strain",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** 到这个游戏刻为止还热着（热石、火种罐）。惰性求值，不逐刻更新。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> HOT_UNTIL =
            TRTRComponents.COMPONENTS.registerComponentType("hot_until",
                    builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));
    /** 石斧已经磨了多少刻。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GRIND_PROGRESS =
            TRTRComponents.COMPONENTS.registerComponentType("grind_progress",
                    builder -> builder.persistent(Codec.intRange(0, StoneAge.GRIND_TICKS)).networkSynchronized(ByteBufCodecs.VAR_INT));

    // —— 实体、附加数据 ——
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<ThrownSpear>> THROWN_SPEAR = ENTITIES.register("thrown_spear",
            () -> EntityType.Builder.<ThrownSpear>of(ThrownSpear::new, MobCategory.MISC).sized(0.25F, 0.25F)
                    .clientTrackingRange(4).updateInterval(10).build("thrown_spear"));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    /** 区块里每块耕地的 N/P/K/pH，稀疏（docs/023 区块附加数据）。读写走 {@link Soils}。 */
    public static final Supplier<AttachmentType<Soils.SoilMap>> SOIL = ATTACHMENTS.register("soil",
            () -> AttachmentType.builder(Soils.SoilMap::new).serialize(Soils.SoilMap.CODEC, map -> !map.isEmpty()).build());
    /** 各只堆肥桶里沤着什么（{@link Compost}）。 */
    public static final Supplier<AttachmentType<Compost.Map>> COMPOST_BINS = ATTACHMENTS.register("compost",
            () -> AttachmentType.builder(Compost.Map::new).serialize(Compost.Map.CODEC, map -> !map.isEmpty()).build());
    /** 各捆干草湿了几成（{@link HayBaleBlock}）。 */
    public static final Supplier<AttachmentType<HayBaleBlock.Stacks>> HAY = ATTACHMENTS.register("hay",
            () -> AttachmentType.builder(HayBaleBlock.Stacks::new).serialize(HayBaleBlock.Stacks.CODEC, stacks -> !stacks.isEmpty()).build());
    /** 动过的草地上还有多少草，稀疏。读写走 {@link Pasture}。 */
    public static final Supplier<AttachmentType<Pasture.Map>> PASTURE = ATTACHMENTS.register("pasture",
            () -> AttachmentType.builder(Pasture.Map::new).serialize(Pasture.Map.CODEC, map -> !map.isEmpty()).build());
    /** 每块地看上去什么样，送给客户端画；从 {@link #SOIL} 重新看得出来，所以不存盘。 */
    public static final Supplier<AttachmentType<FieldLooks.Chunked>> FIELD_LOOKS = ATTACHMENTS.register("field_looks",
            () -> AttachmentType.builder(FieldLooks.Chunked::new).sync(new FieldLooks.Sync()).build());
    /** 牲口的膘看上去有几成，送给客户端画（{@link Husbandry#condition}）；不存盘，吃下一口就又有了。 */
    public static final Supplier<AttachmentType<Float>> FLESHINESS = ATTACHMENTS.register("fleshiness",
            () -> AttachmentType.builder(() -> 1F).sync(ByteBufCodecs.FLOAT).build());
    /** 玩家最近吃过的东西。 */
    public static final Supplier<AttachmentType<List<String>>> DIET = ATTACHMENTS.register("diet",
            () -> AttachmentType.<List<String>>builder(() -> List.of()).serialize(Codec.STRING.listOf()).copyOnDeath().build());
    /** 篝火添柴规则：篝火方块实体上的熄灭时刻；熄灭后记为负的熄灭时刻（灰烬）。0 表示还没记录。 */
    public static final Supplier<AttachmentType<Long>> CAMPFIRE_FUEL = ATTACHMENTS.register("campfire_fuel",
            () -> AttachmentType.builder(() -> 0L).serialize(Codec.LONG).build());

    // —— 标签 ——
    /** 能上晾架、能盐腌的生肉和鱼。 */
    public static final TagKey<Item> RAW_MEAT = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "raw_meat"));

    // —— 游戏规则（docs/021 第七节）——
    public static final GameRules.Key<GameRules.BooleanValue> RULE_CAMPFIRE_FUEL =
            GameRules.register("trtrCampfireFuel", GameRules.Category.MISC, GameRules.BooleanValue.create(false));
    public static final GameRules.Key<GameRules.BooleanValue> RULE_FOOD_SPOILAGE =
            GameRules.register("trtrFoodSpoilage", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SOIL_FERTILITY =
            GameRules.register("trtrSoilFertility", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
    /** 空手摸土直接报数（旧版的读法）；平常只看得出土色、干湿和叶色，准数要取样化验。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_SOIL_NUMBERS =
            GameRules.register("trtrSoilNumbers", GameRules.Category.MISC, GameRules.BooleanValue.create(false));

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        ATTACHMENTS.register(modBus);

        // 打制界面的新形状（docs/020）：矛头、刮削器的边角料还能出一枚箭镞；直接打箭镞一次出两枚。
        KnappingMenu.registerShape(new KnappingMenu.Shape("hand_axe", KnappingPattern.HAND_AXE,
                () -> new ItemStack(HAND_AXE.get()), () -> ItemStack.EMPTY));
        KnappingMenu.registerShape(new KnappingMenu.Shape("spear_point", KnappingPattern.SPEAR_POINT,
                () -> new ItemStack(SPEAR_POINT.get()), () -> new ItemStack(ARROWHEAD.get())));
        KnappingMenu.registerShape(new KnappingMenu.Shape("arrowhead", KnappingPattern.ARROWHEAD,
                () -> new ItemStack(ARROWHEAD.get(), 2), () -> ItemStack.EMPTY));
        KnappingMenu.registerShape(new KnappingMenu.Shape("scraper", KnappingPattern.SCRAPER,
                () -> new ItemStack(FLINT_SCRAPER.get()), () -> new ItemStack(ARROWHEAD.get())));
        KnappingMenu.setUndoTool(stack -> stack.is(HORN.get()));

        RockHardness.registerTool(tool -> tool.is(HAND_AXE.get()) || tool.is(FLINT_SICKLE.get()) || tool.is(FLINT_SPEAR.get())
                ? OptionalDouble.of(RockHardness.H_FLINT)
                : tool.is(ROUGH_STONE_AXE.get()) || tool.is(GROUND_STONE_AXE.get())
                        ? OptionalDouble.of(RockHardness.H_CRUDE_STONE) : OptionalDouble.empty());

        KilnRecipes.register(firing(RAW_CLAY_POT, () -> CLAY_POT_ITEM.get()));
        KilnRecipes.register(firing(RAW_STEAMER, () -> STEAMER.get()));
        KilnRecipes.register(firing(RAW_OIL_LAMP, () -> OIL_LAMP_ITEM.get()));

        // 麦子连皮磨，一件一件，一点不少（process.Milling）。大麦、黍、稻不磨粉：煮粥、蒸饭、酿酒，做不成发面的面包。
        Quern.register(() -> Items.WHEAT, () -> new ItemStack(FLOUR.get()));
        Quern.register(() -> OCHRE.get(), () -> new ItemStack(Items.RED_DYE));
        Quern.register(() -> Items.CHARCOAL, () -> new ItemStack(CHARCOAL_POWDER.get(), 2));
        Quern.register(() -> Items.BONE, () -> new ItemStack(Items.BONE_MEAL, 3));
        // 水处理、中和、苛化沉下来的渣都有用：石膏下田、进水泥，白垩当石灰石粉用。
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(com.trtr.chem.FluidSubstances.GYPSUM, GYPSUM_POWDER, GYPSUM_MOL);
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE, AGRICULTURAL_LIME,
                com.trtr.process.LimeRules.limestone().amountOf(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE) / CALCITE_PARTS);
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(com.trtr.chem.TRTRSubstances.KAOLINITE, () -> Items.CLAY_BALL, com.trtr.process.CementRules.CLAY_KAOLINITE_MOL);
        Quern.register(() -> Items.CALCITE, () -> new ItemStack(AGRICULTURAL_LIME.get(), 2));

        Perishables.bootstrap();

        PlantFood.init();
        SoilSample.init();
        FieldStake.init();
        Greenhouses.init();
        Soils.registerYieldModifier((level, farmland) -> level instanceof net.minecraft.server.level.ServerLevel server ? Greenhouses.mouldFactor(server, farmland.above()) : 1);
        Soils.registerYieldModifier((level, farmland) -> SoilEvents.soddenFactor(level, farmland, level.getBlockState(farmland.above())));
        for (Supplier<? extends Item> item : List.<Supplier<? extends Item>>of(MANURE, WOOD_ASH, () -> Items.BONE_MEAL, RIVER_MUD, AGRICULTURAL_LIME,
                GYPSUM_POWDER, SUPERPHOSPHATE, AMMONIUM_SULFATE, POTASH_FERTILIZER, NITRE_FERTILIZER, THOMAS_PHOSPHATE)) {
            Soils.registerFertilizer(item);
        }
        com.trtr.component.Compositions.registerDefault(LifeModule::fertilizerComposition);
        // High priority: the composter's own port is asked before the one that comes with the game.
        modBus.addListener(net.neoforged.bus.api.EventPriority.HIGH, (net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> {
            var port = net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK;
            event.registerBlockEntity(port, PEN.get(), (pen, side) -> new com.trtr.fluid.ItemPort(pen));
            event.registerBlockEntity(port, LATRINE_PIT.get(), (pit, side) -> new com.trtr.fluid.ItemPort(pit));
            event.registerBlock(port, (level, pos, state, entity, side) -> new Compost.Port(level, pos, side), net.minecraft.world.level.block.Blocks.COMPOSTER);
        });
    }

    /** 一根骨头里的磷酸钙，mol，和骨灰同一个数（{@code leadsilver}）。 */
    private static final double BONE_PHOSPHATE = 1;
    /** 一件石膏粉：一方石膏石（14 mol）磨成十件。 */
    private static final double GYPSUM_MOL = 1.4;
    /** 一桶石灰浆：一份石灰膏（18 mol 熟石灰）兑水调四桶。 */
    private static final double LIMEWASH_MOL = 4.5;
    /** 一件石灰石粉：方解石方块按一方石灰石算，磨成两件。 */
    private static final double CALCITE_PARTS = 2;

    /** 肥料里有什么。撒在地里、化在水里、在化验台上都是它。 */
    private static com.trtr.chem.Mixture fertilizerComposition(ItemStack stack) {
        double t = com.trtr.chem.Heat.AMBIENT_K;
        // 一份：CrystalsRecipe 一件 1 mol，石膏是一起析出来的。
        if (stack.is(SUPERPHOSPHATE.get())) return com.trtr.chem.Mixture.of(t, com.trtr.chem.ChemWorksSubstances.MONOCALCIUM_PHOSPHATE, 1)
                .plus(com.trtr.chem.FluidSubstances.ANHYDRITE, 2);
        if (stack.is(THOMAS_PHOSPHATE.get())) return com.trtr.chem.Mixture.of(t, com.trtr.chem.LeadSilverSubstances.TRICALCIUM_PHOSPHATE,
                com.trtr.process.Steelmaking.PHOSPHATE_PER_FERTILIZER);
        // 水磨一根骨头出四件骨粉，手敲的三件，少的那份崩掉了。骨头里的氮在胶原里，烂得慢，不算。
        if (stack.is(Items.BONE_MEAL)) return com.trtr.chem.Mixture.of(t, com.trtr.chem.LeadSilverSubstances.TRICALCIUM_PHOSPHATE, BONE_PHOSPHATE / 4);
        if (stack.is(NITRE_FERTILIZER.get())) return com.trtr.chem.Mixture.of(t, com.trtr.chem.FluidSubstances.POTASSIUM_NITRATE,
                com.trtr.process.NitreRules.SALTPETER_MOL);
        if (stack.is(POTASH_FERTILIZER.get())) return com.trtr.process.LimeRules.potash();
        if (stack.is(AGRICULTURAL_LIME.get())) return com.trtr.process.LimeRules.limestone().scaled(1 / CALCITE_PARTS);
        if (stack.is(com.trtr.lime.LimeModule.LIMEWASH.get())) return com.trtr.chem.Mixture.of(t, com.trtr.chem.TRTRSubstances.CALCIUM_HYDROXIDE, LIMEWASH_MOL);
        if (stack.is(GYPSUM_POWDER.get())) return com.trtr.chem.Mixture.of(t, com.trtr.chem.FluidSubstances.GYPSUM, GYPSUM_MOL);
        return null;
    }

    /** 刮削类工具：刮削器、手斧。刮皮、削骨针；原有的刮刀（TRTRItems.isKnife）照旧。 */
    public static boolean isScraper(ItemStack stack) {
        return stack.is(FLINT_SCRAPER.get()) || stack.is(HAND_AXE.get()) || stack.is(LifeGaps.OBSIDIAN_FLAKE.get());
    }

    /** 生坯烧到土器（≥ 1050 K）成器。 */
    private static KilnRecipes.Rule firing(Supplier<? extends Item> raw, Supplier<? extends Item> fired) {
        return new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(raw.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW ? null
                        : new ItemStack(fired.get(), stack.getCount());
            }
        };
    }

    private static DeferredItem<Item> item(String name) {
        return I.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> food(String name, int nutrition, float saturation) {
        return I.registerItem(name, Item::new, new Item.Properties()
                .food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build()));
    }

    private static DeferredItem<LifeItems.GearItem> gear(String name, EquipmentSlot slot, Gear gear, int durability) {
        return I.register(name, () -> new LifeItems.GearItem(new Item.Properties().durability(durability), slot, gear));
    }

    private static DeferredBlock<LifeBlocks.LifeCropBlock> crop(String name, Supplier<Item> seed) {
        return B.register(name, () -> new LifeBlocks.LifeCropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
                .noCollission().randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY), seed));
    }

    private static BlockBehaviour.Properties hay() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.5F).sound(SoundType.GRASS).ignitedByLava();
    }

    private static BlockBehaviour.Properties wood(float strength) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(strength).sound(SoundType.WOOD);
    }

    /** 保质期类别，给别的模块登记自己的易腐食物用（见 {@link Perishables#register}）。 */
    public static Freshness.Kind freshnessOf(ItemStack stack) {
        return Perishables.kind(stack);
    }

    private LifeModule() {}
}
