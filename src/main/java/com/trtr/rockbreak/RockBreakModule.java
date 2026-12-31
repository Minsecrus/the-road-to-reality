package com.trtr.rockbreak;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.module.Module;
import com.trtr.process.RoofStability;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 破岩模块（docs/019 一、二顶板与支护）：岩石损伤池、石锤、木楔、火烧法、爆破、碎石堆、顶板塌落与支护、石材。
 * 规则在 process.RockDamage / FireSetting / Blasting / RoofStability。
 */
@Module
public final class RockBreakModule {
    // ---- 区块附加数据
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    public static final Supplier<AttachmentType<RockData>> ROCK_DATA = ATTACHMENTS.register("rock_damage",
            () -> AttachmentType.builder(RockData::new).serialize(RockData.SERIALIZER).sync(RockData.SYNC).build());

    // ---- 标签
    /** 有损伤池、能塌落的天然岩石。 */
    public static final TagKey<Block> NATURAL_ROCK = blockTag("natural_rock");
    /** 层理发育、木楔有效的岩石。 */
    public static final TagKey<Block> LAYERED_ROCK = blockTag("layered_rock");
    /** 碎裂时按自己的战利品表掉落（矿块）而不是变成碎石堆的岩石；另含 c:ores。 */
    public static final TagKey<Block> ORE_ROCK = blockTag("ore_rock");
    /** 能当火烧法热源的方块（须带 lit 状态）。 */
    public static final TagKey<Block> ROCK_HEATERS = blockTag("rock_heaters");
    public static final TagKey<Block> ROOF_HARD = blockTag("roof/hard");
    public static final TagKey<Block> ROOF_LAYERED = blockTag("roof/layered");
    public static final TagKey<Block> ROOF_WEAK = blockTag("roof/weak");
    /** 钢钎。钢还没有，暂时为空。 */
    public static final TagKey<Item> ROCK_DRILLS = itemTag("rock_drills");
    /** 风钻：要压缩空气（井巷模块的储气罐），20/秒。 */
    public static final TagKey<Item> PNEUMATIC_DRILLS = itemTag("pneumatic_drills");
    /** 铁楔与羽楔：打进空炮眼里。 */
    public static final TagKey<Item> IRON_WEDGES = itemTag("iron_wedges");
    /** 涂在木支护上防腐的东西（煤焦油、沥青）。 */
    public static final TagKey<Item> TIMBER_PRESERVATIVES = itemTag("timber_preservatives");
    /** 铁、钢支架和大梁：带 horizontal_axis 属性的横梁；跨度看方块（SteelSupportBlock.span），别的按 5 格。 */
    public static final TagKey<Block> STEEL_SUPPORTS = blockTag("roof_supports/steel");
    /** 火烧法烧不裂、只会烧成生石灰的岩石（石灰岩）。 */
    public static final TagKey<Block> CALCINING_ROCK = blockTag("rocks/limestone");
    public static final TagKey<Block> QUARTZ_ROCK = blockTag("rocks/quartz_rich");
    public static final TagKey<Block> MAFIC_ROCK = blockTag("rocks/mafic");
    /** 凿子。由金属工具模块填入。 */
    public static final TagKey<Item> CHISELS = itemTag("chisels");

    // ---- 方块
    public static final DeferredBlock<RubbleBlock> RUBBLE = TRTRBlocks.BLOCKS.register("rubble",
            () -> new RubbleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.6F)
                    .sound(SoundType.GRAVEL).noOcclusion()));
    public static final DeferredBlock<DrillHoleBlock> DRILL_HOLE = TRTRBlocks.BLOCKS.register("drill_hole",
            () -> new DrillHoleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5F, 6.0F)
                    .sound(SoundType.STONE).noLootTable()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 4 : 0)));
    public static final DeferredBlock<TimberPropBlock> TIMBER_PROP = TRTRBlocks.BLOCKS.register("timber_prop",
            () -> new TimberPropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                    .sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredBlock<TimberSetBlock> TIMBER_SET = TRTRBlocks.BLOCKS.register("timber_set",
            () -> new TimberSetBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F)
                    .sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredBlock<Block> MASONRY_ARCH = TRTRBlocks.BLOCKS.registerSimpleBlock("masonry_arch",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5F, 6.0F).sound(SoundType.STONE));

    /** 铁、钢支架的横梁：工字钢，跨 5 格，不腐。 */
    public static final DeferredBlock<SteelSupportBlock> STEEL_SUPPORT = beam("steel_support", RoofStability.STEEL_SUPPORT_SPAN);
    /** 轧机轧的顶板大梁：熟铁跨 8 格，钢跨 10 格。 */
    public static final DeferredBlock<SteelSupportBlock> IRON_GIRDER = beam("iron_girder", RoofStability.IRON_GIRDER_SPAN);
    public static final DeferredBlock<SteelSupportBlock> STEEL_GIRDER = beam("steel_girder", RoofStability.STEEL_GIRDER_SPAN);

    private static DeferredBlock<SteelSupportBlock> beam(String name, int span) {
        return TRTRBlocks.BLOCKS.register(name, () -> new SteelSupportBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                .strength(4.0F, 8.0F).sound(SoundType.METAL).noOcclusion(), span));
    }

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DrillHoleBlockEntity>> DRILL_HOLE_ENTITY =
            TRTRBlockEntities.TYPES.register("drill_hole", () -> BlockEntityType.Builder
                    .of(DrillHoleBlockEntity::new, DRILL_HOLE.get()).build(null));

    // ---- 物品
    public static final DeferredItem<BlockItem> RUBBLE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(RUBBLE);
    public static final DeferredItem<BlockItem> TIMBER_PROP_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TIMBER_PROP);
    public static final DeferredItem<BlockItem> TIMBER_SET_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TIMBER_SET);
    public static final DeferredItem<BlockItem> MASONRY_ARCH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MASONRY_ARCH);

    public static final DeferredItem<BlockItem> STEEL_SUPPORT_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STEEL_SUPPORT);
    public static final DeferredItem<BlockItem> IRON_GIRDER_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(IRON_GIRDER);
    public static final DeferredItem<BlockItem> STEEL_GIRDER_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STEEL_GIRDER);
    /** 铁楔与羽楔（M3）：打进空炮眼，强度 12，沿一排炮眼裂下石坯。 */
    public static final DeferredItem<Item> PLUG_AND_FEATHERS = TRTRItems.ITEMS.registerItem("plug_and_feathers", Item::new,
            new Item.Properties().durability(96));
    /** 钢钎（M3c）：配锤打炮眼，20 击一个；潜行时直接破岩，4/击。 */
    public static final DeferredItem<Item> DRILL_STEEL = TRTRItems.ITEMS.registerItem("drill_steel", Item::new,
            new Item.Properties().durability(480));

    public static final DeferredItem<Item> WOODEN_WEDGE = TRTRItems.ITEMS.registerItem("wooden_wedge", Item::new);
    /** 黑火药。配方由化学模块提供（硝石 + 硫 + 木炭）。 */
    public static final DeferredItem<Item> BLACK_POWDER = TRTRItems.ITEMS.registerItem("black_powder", Item::new);
    /** 引线。配方由化学模块提供。 */
    public static final DeferredItem<Item> FUSE = TRTRItems.ITEMS.registerItem("fuse", Item::new);
    /** 测试用钎子：只在创造模式物品栏里，一下打出炮眼。 */
    public static final DeferredItem<Item> CREATIVE_ROCK_DRILL = TRTRItems.ITEMS.registerItem("creative_rock_drill",
            Item::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

    public static final DeferredItem<Item> STONE_BLANK = TRTRItems.ITEMS.registerItem("stone_blank", StoneGrade.BlankItem::new);
    /** 石坯的软硬（soft / hard；中等的不写），见 {@link StoneGrade}。 */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<String>> STONE_GRADE =
            com.trtr.TRTRComponents.COMPONENTS.registerComponentType("stone_grade", builder -> builder
                    .persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));
    /** 铜凿：砂岩、石灰岩、大理岩这样的软石用它就够。 */
    public static final DeferredItem<Item> COPPER_CHISEL = TRTRItems.ITEMS.registerItem("copper_chisel", StoneGrade.CopperChiselItem::new,
            new Item.Properties().durability(96));
    public static final DeferredItem<Item> SQUARED_STONE = TRTRItems.ITEMS.registerItem("squared_stone", Item::new);
    public static final DeferredItem<Item> CUT_STONE_SLAB = TRTRItems.ITEMS.registerItem("cut_stone_slab", Item::new);
    public static final DeferredItem<Item> MILLSTONE = TRTRItems.ITEMS.registerItem("millstone_wheel", Item::new,
            new Item.Properties().stacksTo(16));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ChiselRecipe>> CHISELLING =
            TRTRRecipes.SERIALIZERS.register("chiselling", ChiselRecipe.Serializer::new);

    /** 游戏规则 trtrRoofCollapse（默认开）。在公共初始化阶段登记。 */
    private static GameRules.Key<GameRules.BooleanValue> roofCollapse;

    public static GameRules.Key<GameRules.BooleanValue> roofCollapseRule() {
        return roofCollapse;
    }

    public static boolean isDrill(ItemStack stack) {
        return stack.is(ROCK_DRILLS) || stack.is(CREATIVE_ROCK_DRILL.get());
    }

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() ->
                roofCollapse = GameRules.register("trtrRoofCollapse", GameRules.Category.MISC,
                        GameRules.BooleanValue.create(true))));
    }

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private RockBreakModule() {}
}
