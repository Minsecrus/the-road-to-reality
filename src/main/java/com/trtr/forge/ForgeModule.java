package com.trtr.forge;

import java.util.OptionalDouble;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.chem.IronProperties;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 锻造模块（docs/013 锻打、熟铁工具、渗碳、淬火与回火）：从"一块带成分的铁坯"开始的全部热加工。
 * 规则在 com.trtr.process（ForgeHeat、Forging、Carburising）与 com.trtr.chem.IronProperties。
 */
@Module
public final class ForgeModule {
    /** 熟铁的材料族数值（docs/017）。每件工具实际的硬度、速度、耐久按成分与热处理另算。 */
    public static final Tier IRON_TIER = new SimpleTier(BlockTags.INCORRECT_FOR_IRON_TOOL,
            IronProperties.Family.WROUGHT_IRON.baseDurability(), (float) IronProperties.Family.WROUGHT_IRON.baseSpeed(),
            2.0F, 0, () -> Ingredient.EMPTY);

    // —— 料 ——
    public static final DeferredItem<Item> IRON_BLOOM = hot("iron_bloom", 1);
    public static final DeferredItem<Item> WROUGHT_IRON_BAR = hot("wrought_iron_bar", 64);
    public static final DeferredItem<Item> IRON_PLATE = hot("iron_plate", 64);
    public static final DeferredItem<Item> IRON_PIPE = hot("iron_pipe", 64);
    public static final DeferredItem<Item> IRON_NAILS = hot("iron_nails", 64);
    public static final DeferredItem<Item> IRON_CHAIN = hot("iron_chain", 64);
    public static final DeferredItem<Item> IRON_SCRAP = hot("iron_scrap", 64);

    // —— 工具 ——
    public static final DeferredItem<TongsItem> WOODEN_TONGS = TRTRItems.ITEMS.register("wooden_tongs",
            () -> new TongsItem(new Item.Properties().durability(16)));
    public static final DeferredItem<TongsItem> IRON_TONGS = TRTRItems.ITEMS.register("iron_tongs",
            () -> new TongsItem(new Item.Properties().durability(250)));
    public static final DeferredItem<Item> PUNCH = TRTRItems.ITEMS.registerItem("punch", Item::new,
            new Item.Properties().durability(64));
    public static final DeferredItem<CarburisingBoxItem> CARBURISING_BOX = TRTRItems.ITEMS.register("carburising_box",
            () -> new CarburisingBoxItem(new Item.Properties().stacksTo(16)));

    // —— 方块 ——
    public static final DeferredBlock<ForgeHearthBlock> FORGE_HEARTH = TRTRBlocks.BLOCKS.register("forge_hearth",
            () -> new ForgeHearthBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
                    .strength(2.0F).sound(SoundType.STONE).noOcclusion()
                    .lightLevel(com.trtr.block.FireGlow::light)));
    public static final DeferredBlock<ForgeAnvilBlock> STONE_ANVIL = TRTRBlocks.BLOCKS.register("stone_anvil",
            () -> new ForgeAnvilBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(1.5F).sound(SoundType.STONE).noOcclusion(), true));
    public static final DeferredBlock<ForgeAnvilBlock> IRON_ANVIL = TRTRBlocks.BLOCKS.register("iron_anvil",
            () -> new ForgeAnvilBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(5.0F).sound(SoundType.ANVIL).noOcclusion(), false));
    public static final DeferredBlock<QuenchOilBlock> QUENCH_OIL = TRTRBlocks.BLOCKS.register("quench_oil",
            () -> new QuenchOilBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN)
                    .strength(1.0F).sound(SoundType.DECORATED_POT).noOcclusion()));

    public static final DeferredItem<BlockItem> FORGE_HEARTH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(FORGE_HEARTH);
    public static final DeferredItem<BlockItem> STONE_ANVIL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STONE_ANVIL);
    public static final DeferredItem<BlockItem> IRON_ANVIL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(IRON_ANVIL);
    public static final DeferredItem<BlockItem> QUENCH_OIL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(QUENCH_OIL);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ForgeHearthBlockEntity>> FORGE_HEARTH_ENTITY =
            TRTRBlockEntities.TYPES.register("forge_hearth", () -> BlockEntityType.Builder
                    .of(ForgeHearthBlockEntity::new, FORGE_HEARTH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ForgeAnvilBlockEntity>> ANVIL_ENTITY =
            TRTRBlockEntities.TYPES.register("forge_anvil", () -> BlockEntityType.Builder
                    .of(ForgeAnvilBlockEntity::new, STONE_ANVIL.get(), IRON_ANVIL.get()).build(null));

    // —— 配方类型 ——
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IronToolAssemblyRecipe>> IRON_TOOL_ASSEMBLY =
            TRTRRecipes.SERIALIZERS.register("iron_tool_assembly", IronToolAssemblyRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CarburisingPackRecipe>> CARBURISING_PACK =
            TRTRRecipes.SERIALIZERS.register("carburising_pack",
                    () -> new SimpleCraftingRecipeSerializer<>(CarburisingPackRecipe::new));

    /** 锯：合成格里一根原木锯成 5 块板，锯留下、磨损 1。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ToolUseRecipe.Sawing>> SAWING =
            TRTRRecipes.SERIALIZERS.register("sawing", () -> new SimpleCraftingRecipeSerializer<>(ToolUseRecipe.Sawing::new));
    /** 锉：合成格里把一件磨钝的铁工具锉利，补回四分之一耐久，锉留下、磨损 2。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ToolUseRecipe.Filing>> FILING =
            TRTRRecipes.SERIALIZERS.register("filing", () -> new SimpleCraftingRecipeSerializer<>(ToolUseRecipe.Filing::new));

    /** 拆：锤子敲散旧工具、旧板甲，得到带着磨损的工具头、甲片，好回炉重锻。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ToolUseRecipe.Dismantling>> DISMANTLING =
            TRTRRecipes.SERIALIZERS.register("dismantling", () -> new SimpleCraftingRecipeSerializer<>(ToolUseRecipe.Dismantling::new));

    private static DeferredItem<Item> hot(String name, int stackSize) {
        return TRTRItems.ITEMS.register(name, () -> new HotItem(new Item.Properties().stacksTo(stackSize)));
    }

    public static void init(IEventBus modBus) {
        ForgeSubstances.bootstrap();
        ForgeComponents.bootstrap();
        ToolKind.values();
        Compositions.registerDefault(Workpieces::defaultComposition);
        RockHardness.registerTool(stack -> Workpieces.isIronTool(stack)
                ? OptionalDouble.of(Workpieces.hardness(stack)) : OptionalDouble.empty());
        RockHardness.registerSpeedFactor(stack -> Workpieces.isIronTool(stack)
                ? Workpieces.miningSpeed(stack) / IRON_TIER.getSpeed()
                : 1.0);
        KilnRecipes.register(CarburisingBoxItem.KILN_RULE);
    }

    private ForgeModule() {}
}
