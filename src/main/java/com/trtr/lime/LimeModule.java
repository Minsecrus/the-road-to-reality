package com.trtr.lime;

import java.util.OptionalDouble;

import com.mojang.serialization.Codec;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.process.GlassRules;
import com.trtr.process.LimeRules;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M3a 石灰与玻璃（docs/013）。规则在 process.LimeRules、process.GlassRules，炉窑建立在
 * multiblock 的扫描器和 process.FurnaceModel 上（docs/025）。
 */
@Module
public final class LimeModule {
    // ---- blocks
    private static BlockBehaviour.Properties stone(MapColor color, float strength) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(strength, 6.0F).sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties furnace(MapColor color) {
        return stone(color, 2.0F).noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0);
    }

    /** 石灰岩（临时的矿石式生成，待 015 的岩性生成器替换；id 保持不变）。 */
    public static final DeferredBlock<Block> LIMESTONE =
            TRTRBlocks.BLOCKS.registerSimpleBlock("limestone", stone(MapColor.SAND, 1.5F));
    /** 泥灰岩：含黏土 15% 的石灰岩，烧成水硬石灰。 */
    public static final DeferredBlock<Block> MARLY_LIMESTONE =
            TRTRBlocks.BLOCKS.registerSimpleBlock("marly_limestone", stone(MapColor.TERRACOTTA_WHITE, 1.2F));
    /** 耐火黏土：方块由地质模块登记（煤层底板），挖开得耐火黏土团。 */
    public static final DeferredBlock<Block> FIRECLAY = com.trtr.geology.GeologyModule.FIRECLAY;
    /** 三合土。 */
    public static final DeferredBlock<Block> TABBY =
            TRTRBlocks.BLOCKS.registerSimpleBlock("tabby", stone(MapColor.QUARTZ, 1.8F));
    public static final DeferredBlock<Block> REFRACTORY_BRICKS =
            TRTRBlocks.BLOCKS.registerSimpleBlock("refractory_bricks", stone(MapColor.TERRACOTTA_YELLOW, 2.5F));
    public static final DeferredBlock<MortaredBlock> MORTARED_BRICKS = TRTRBlocks.BLOCKS.register("mortared_bricks",
            () -> new MortaredBlock(stone(MapColor.COLOR_RED, 2.5F)));
    public static final DeferredBlock<MortaredBlock> MORTARED_REFRACTORY_BRICKS =
            TRTRBlocks.BLOCKS.register("mortared_refractory_bricks",
                    () -> new MortaredBlock(stone(MapColor.TERRACOTTA_YELLOW, 3.0F)));
    /** 刷了石灰浆的墙（docs/013 石灰浆：刷墙）。 */
    public static final DeferredBlock<Block> WHITEWASHED_BRICKS =
            TRTRBlocks.BLOCKS.registerSimpleBlock("whitewashed_bricks", stone(MapColor.SNOW, 2.0F));
    public static final DeferredBlock<Block> WHITEWASHED_STONE =
            TRTRBlocks.BLOCKS.registerSimpleBlock("whitewashed_stone", stone(MapColor.SNOW, 1.5F));
    public static final DeferredBlock<Block> WHITEWASHED_PLANKS = TRTRBlocks.BLOCKS.registerSimpleBlock("whitewashed_planks",
            BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava());
    public static final DeferredBlock<FurnaceCoreBlock> KILN_HEARTH = TRTRBlocks.BLOCKS.register("kiln_hearth",
            () -> new FurnaceCoreBlock(furnace(MapColor.COLOR_RED), FurnaceCoreBlock.mouth(5, 2, 11, 10, 4),
                    () -> LimeModule.KILN_HEARTH_ENTITY.get()));
    public static final DeferredBlock<FurnaceCoreBlock> GLASS_FURNACE = TRTRBlocks.BLOCKS.register("glass_furnace",
            () -> new FurnaceCoreBlock(furnace(MapColor.TERRACOTTA_YELLOW), FurnaceCoreBlock.mouth(4, 5, 12, 12, 4),
                    () -> LimeModule.GLASS_FURNACE_ENTITY.get()));
    public static final DeferredBlock<FurnaceCoreBlock> ANNEALING_OVEN = TRTRBlocks.BLOCKS.register("annealing_oven",
            () -> new FurnaceCoreBlock(furnace(MapColor.COLOR_RED), FurnaceCoreBlock.mouth(3, 4, 13, 8, 6),
                    () -> LimeModule.ANNEALING_OVEN_ENTITY.get()));
    public static final DeferredBlock<SlakingPitBlock> SLAKING_PIT = TRTRBlocks.BLOCKS.register("slaking_pit",
            () -> new SlakingPitBlock(stone(MapColor.STONE, 1.5F).noOcclusion()));

    // ---- block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<KilnHearthBlockEntity>> KILN_HEARTH_ENTITY =
            TRTRBlockEntities.TYPES.register("kiln_hearth", () -> BlockEntityType.Builder
                    .of(KilnHearthBlockEntity::new, KILN_HEARTH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GlassFurnaceBlockEntity>> GLASS_FURNACE_ENTITY =
            TRTRBlockEntities.TYPES.register("glass_furnace", () -> BlockEntityType.Builder
                    .of(GlassFurnaceBlockEntity::new, GLASS_FURNACE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AnnealingOvenBlockEntity>> ANNEALING_OVEN_ENTITY =
            TRTRBlockEntities.TYPES.register("annealing_oven", () -> BlockEntityType.Builder
                    .of(AnnealingOvenBlockEntity::new, ANNEALING_OVEN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlakingPitBlockEntity>> SLAKING_PIT_ENTITY =
            TRTRBlockEntities.TYPES.register("slaking_pit", () -> BlockEntityType.Builder
                    .of(SlakingPitBlockEntity::new, SLAKING_PIT.get()).build(null));

    // ---- components
    /** 刚吹成、还没退火的玻璃制品。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> UNANNEALED =
            TRTRComponents.COMPONENTS.registerComponentType("unannealed",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** 玻璃制品的壁厚：thick、even、thin。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> GLASS_WALL =
            TRTRComponents.COMPONENTS.registerComponentType("glass_wall",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** 吹管上挑着的玻璃料。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Composition>> GATHER =
            TRTRComponents.COMPONENTS.registerComponentType("gather",
                    builder -> builder.persistent(Composition.CODEC).networkSynchronized(Composition.STREAM_CODEC));
    /** 吹管选定的器形（Glassware.Shape 的序号）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> GLASS_SHAPE =
            TRTRComponents.COMPONENTS.registerComponentType("glass_shape",
                    builder -> builder.persistent(Codec.intRange(0, 64)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 坯体或陶器上的釉：ash、lead、salt。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> GLAZE =
            TRTRComponents.COMPONENTS.registerComponentType("glaze",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** 陶缸里封着的生石灰份数。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CROCK_LIME =
            TRTRComponents.COMPONENTS.registerComponentType("crock_lime",
                    builder -> builder.persistent(Codec.intRange(0, CrockItem.CAPACITY)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 放大镜的镜片是铅玻璃。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> FLINT_LENS =
            TRTRComponents.COMPONENTS.registerComponentType("flint_lens",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<LimeCraftRecipes.Magnifier>> MAGNIFIER_RECIPE =
            com.trtr.TRTRRecipes.SERIALIZERS.register("magnifier", () ->
                    new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(LimeCraftRecipes.Magnifier::new));
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<LimeCraftRecipes.Soap>> SOAP_RECIPE =
            com.trtr.TRTRRecipes.SERIALIZERS.register("glassmakers_soap", () ->
                    new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(LimeCraftRecipes.Soap::new));

    // ---- items
    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> ware(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new, new Item.Properties().stacksTo(16));
    }

    public static final DeferredItem<QuicklimeItem> QUICKLIME = TRTRItems.ITEMS.registerItem("quicklime", QuicklimeItem::new);
    public static final DeferredItem<Item> HYDRAULIC_LIME = item("hydraulic_lime");
    public static final DeferredItem<Item> SLAKED_LIME = item("slaked_lime");
    public static final DeferredItem<Item> FRESH_LIME_PUTTY = item("fresh_lime_putty");
    public static final DeferredItem<Item> LIME_PUTTY = item("lime_putty");
    public static final DeferredItem<MortarItem> LIME_MORTAR =
            TRTRItems.ITEMS.registerItem("lime_mortar", properties -> new MortarItem(properties, false));
    public static final DeferredItem<MortarItem> HYDRAULIC_MORTAR =
            TRTRItems.ITEMS.registerItem("hydraulic_mortar", properties -> new MortarItem(properties, true));
    public static final DeferredItem<LimewashItem> LIMEWASH = TRTRItems.ITEMS.registerItem("limewash", LimewashItem::new);
    /** 生灰砂浆：没陈伏的石灰膏拌的，勾上去过几分钟爆裂。 */
    public static final DeferredItem<MortarItem> RAW_LIME_MORTAR =
            TRTRItems.ITEMS.registerItem("raw_lime_mortar", properties -> new MortarItem(properties, false, true));
    /** 碱灰：烧盐角草得的灰，三份淋洗出一份纯碱（天然碱的早期来源）。 */
    public static final DeferredItem<Item> BARILLA = item("barilla");
    /** 硼砂：行商带来的（没有矿点，见 docs/034）。 */
    public static final DeferredItem<Item> BORAX = item("borax");
    /** 玻璃匠的肥皂：拣净的软锰矿，一份 0.5 mol MnO2。 */
    public static final DeferredItem<Item> GLASSMAKERS_SOAP = item("glassmakers_soap");
    public static final DeferredItem<MagnifierItem> MAGNIFIER = TRTRItems.ITEMS.registerItem("magnifier", MagnifierItem::new,
            new Item.Properties().durability(128));
    public static final DeferredItem<Item> FIRECLAY_BALL = item("fireclay_ball");
    public static final DeferredItem<Item> CHAMOTTE = item("chamotte");
    public static final DeferredItem<Item> GROG = item("grog");
    public static final DeferredItem<Item> RAW_REFRACTORY_BRICK = item("raw_refractory_brick");
    public static final DeferredItem<Item> REFRACTORY_BRICK = item("refractory_brick");
    public static final DeferredItem<Item> WOOD_ASH = item("wood_ash");
    public static final DeferredItem<Item> POTASH = item("potash");
    public static final DeferredItem<Item> GLASS_BATCH = item("glass_batch");
    public static final DeferredItem<BlowpipeItem> BLOWPIPE =
            TRTRItems.ITEMS.registerItem("blowpipe", BlowpipeItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> GLASS_FLASK = ware("glass_flask");
    public static final DeferredItem<Item> GLASS_RETORT = ware("glass_retort");
    public static final DeferredItem<Item> GLASS_TUBE = ware("glass_tube");
    public static final DeferredItem<Item> GLASS_LENS = ware("glass_lens");
    public static final DeferredItem<Item> LAMP_CHIMNEY = ware("lamp_chimney");
    public static final DeferredItem<Item> GLASS_CYLINDER = ware("glass_cylinder");
    public static final DeferredItem<Item> ASH_GLAZE = item("ash_glaze");
    public static final DeferredItem<Item> LEAD_GLAZE = item("lead_glaze");
    public static final DeferredItem<Item> RAW_CROCK = ware("raw_crock");
    public static final DeferredItem<CrockItem> CROCK = TRTRItems.ITEMS.registerItem("crock", CrockItem::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<BlockItem> WHITEWASHED_BRICKS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WHITEWASHED_BRICKS);
    public static final DeferredItem<BlockItem> WHITEWASHED_STONE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WHITEWASHED_STONE);
    public static final DeferredItem<BlockItem> WHITEWASHED_PLANKS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WHITEWASHED_PLANKS);

    public static final DeferredItem<BlockItem> LIMESTONE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(LIMESTONE);
    public static final DeferredItem<BlockItem> MARLY_LIMESTONE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MARLY_LIMESTONE);
    public static final DeferredItem<BlockItem> TABBY_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TABBY);
    public static final DeferredItem<BlockItem> REFRACTORY_BRICKS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(REFRACTORY_BRICKS);
    public static final DeferredItem<BlockItem> MORTARED_BRICKS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MORTARED_BRICKS);
    public static final DeferredItem<BlockItem> MORTARED_REFRACTORY_BRICKS_ITEM =
            TRTRItems.ITEMS.registerSimpleBlockItem(MORTARED_REFRACTORY_BRICKS);
    public static final DeferredItem<BlockItem> KILN_HEARTH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(KILN_HEARTH);
    public static final DeferredItem<BlockItem> GLASS_FURNACE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(GLASS_FURNACE);
    public static final DeferredItem<BlockItem> ANNEALING_OVEN_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(ANNEALING_OVEN);
    public static final DeferredItem<BlockItem> SLAKING_PIT_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SLAKING_PIT);

    /** 能在窑里煅烧的石头的成分；不是这类石头返回 null。 */
    public static Mixture stoneOf(ItemStack stack) {
        if (stack.is(LIMESTONE_ITEM.get())) return LimeRules.limestone();
        if (stack.is(MARLY_LIMESTONE_ITEM.get())) return LimeRules.marl();
        return null;
    }

    public static LimeRules.Glaze glazeOf(ItemStack stack) {
        String key = stack.get(GLAZE.get());
        return key == null ? null : LimeRules.Glaze.byKey(key);
    }

    /** 不带成分组件的物品的默认成分（玻璃窑按它装料，消化坑按它算耗水）。 */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(QUICKLIME.get())) return LimeRules.quicklime();
        if (stack.is(SLAKED_LIME.get())) return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, 18);
        if (stack.is(WOOD_ASH.get())) return LimeRules.woodAsh();
        if (stack.is(POTASH.get())) return LimeRules.potash();
        if (stack.is(GLASS_BATCH.get())) return GlassRules.potashBatch(false);
        if (stack.is(BARILLA.get())) return Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LimeChemistry.SODIUM_CARBONATE, 1.0 / 3)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, 1.2).plus(TRTRSubstances.SILICA, 0.5);
        if (stack.is(BORAX.get())) return Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LimeChemistry.BORAX, GlassRules.BATCH_BORAX_MOL);
        if (stack.is(GLASSMAKERS_SOAP.get())) return Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LimeChemistry.PYROLUSITE, GlassRules.SOAP_MOL);
        if (stack.is(Items.SAND) || stack.is(Items.RED_SAND)) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, GlassRules.BATCH_SILICA_MOL)
                    .plus(TRTRSubstances.HEMATITE, GlassRules.SAND_IRON_MOL * (stack.is(Items.RED_SAND) ? 3 : 1));
        }
        if (stack.is(Items.QUARTZ)) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, GlassRules.BATCH_SILICA_MOL)
                    .plus(TRTRSubstances.HEMATITE, GlassRules.QUARTZ_IRON_MOL);
        }
        Mixture stone = stoneOf(stack);
        return stone;
    }

    private static ItemStack sameCount(Item item, ItemStack from) {
        return new ItemStack(item, from.getCount());
    }

    /** 陶窑规则：耐火黏土烧成熟料块。 */
    private static final KilnRecipes.Rule CHAMOTTE_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return stack.is(FIRECLAY_BALL.get());
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            return LimeRules.chamotteFired(temperatureK) ? sameCount(CHAMOTTE.get(), stack) : null;
        }
    };

    /** 陶窑规则：耐火砖坯要 1500 K，陶窑到不了，得用砖砌的大窑。 */
    private static final KilnRecipes.Rule REFRACTORY_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return stack.is(RAW_REFRACTORY_BRICK.get());
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            return LimeRules.refractoryFired(temperatureK) ? sameCount(REFRACTORY_BRICK.get(), stack) : null;
        }
    };

    /**
     * 陶窑规则：缸坯。不上釉的烧到炻器温度成缸；上了釉的按釉的成熟温度（灰釉、盐釉 1500 K，铅釉 1150 K），
     * 烧成后釉留在成品上。三种釉共用这一条规则，区别只在坯体上的釉组件。
     */
    private static final KilnRecipes.Rule CROCK_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return stack.is(RAW_CROCK.get());
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            LimeRules.Glaze glaze = glazeOf(stack);
            if (!LimeRules.wareMatures(glaze, temperatureK)) {
                return null;
            }
            ItemStack fired = sameCount(CROCK.get(), stack);
            if (glaze != null) {
                fired.set(GLAZE.get(), glaze.key());
            }
            return fired;
        }
    };

    /** 陶窑规则：盐角草烧成碱灰（任何够红的火）。 */
    private static final KilnRecipes.Rule BARILLA_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return stack.is(com.trtr.geology.GeologyModule.PLANTS.get("saltwort").get().asItem());
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            return temperatureK >= 800 ? sameCount(BARILLA.get(), stack) : null;
        }
    };

    /** 盐釉放出的氯化氢熏死窑周围这么多格里的草木（窑口正上方接了烟囱、烟道就不熏）。 */
    public static final int SALT_FUME_RADIUS = 4;

    /** 投了 salt 份盐：每份放出 1 mol 氯化氢（2NaCl + H2O + SiO2 → Na2SiO3 + 2HCl）；没有排烟则周围的草木枯死。 */
    public static void saltFumes(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, int salt) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || salt <= 0) {
            return;
        }
        com.trtr.fluid.Atmosphere.release(server, pos, TRTRSubstances.byId("hydrochloric_acid"), salt);
        if (server.getBlockState(pos.above()).is(com.trtr.fluid.Atmosphere.CHIMNEY)) {
            return;
        }
        int r = SALT_FUME_RADIUS;
        for (net.minecraft.core.BlockPos at : net.minecraft.core.BlockPos.betweenClosed(pos.offset(-r, -1, -r), pos.offset(r, r, r))) {
            net.minecraft.world.level.block.state.BlockState state = server.getBlockState(at);
            if (state.is(net.minecraft.tags.BlockTags.FLOWERS) || state.is(net.minecraft.tags.BlockTags.SAPLINGS)
                    || state.is(net.minecraft.tags.BlockTags.CROPS) || state.is(net.minecraft.tags.BlockTags.LEAVES)
                    || state.is(net.minecraft.world.level.block.Blocks.SHORT_GRASS) || state.is(net.minecraft.world.level.block.Blocks.FERN)
                    || state.is(net.minecraft.world.level.block.Blocks.TALL_GRASS)) {
                net.minecraft.world.level.block.state.BlockState dead = net.minecraft.world.level.block.Blocks.DEAD_BUSH.defaultBlockState();
                server.setBlock(at, !state.is(net.minecraft.tags.BlockTags.LEAVES) && dead.canSurvive(server, at) ? dead
                        : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
        }
    }

    public static void init(IEventBus modBus) {
        // Substances are looked up by id when item components are decoded, so they must exist before any world loads.
        com.trtr.chem.LimeChemistry.all();
        KilnRecipes.register(CHAMOTTE_RULE);
        KilnRecipes.register(REFRACTORY_RULE);
        KilnRecipes.register(CROCK_RULE);
        KilnRecipes.register(BARILLA_RULE);
        // 石灰的去处（docs/013 石灰浆：改土）：熟石灰、石灰浆撒在耕地上 pH +1.0。
        com.trtr.life.Soils.registerFertilizer(() -> SLAKED_LIME.get(), com.trtr.process.SoilRules.Fertilizer.LIME);
        com.trtr.life.Soils.registerFertilizer(() -> LIMEWASH.get(), com.trtr.process.SoilRules.Fertilizer.LIME);
        Compositions.registerDefault(LimeModule::defaultComposition);
        RockHardness.registerRock(state -> state.is(LIMESTONE.get()) ? OptionalDouble.of(3.0)
                : state.is(MARLY_LIMESTONE.get()) ? OptionalDouble.of(2.5) : OptionalDouble.empty());
    }

    private LimeModule() {}
}
