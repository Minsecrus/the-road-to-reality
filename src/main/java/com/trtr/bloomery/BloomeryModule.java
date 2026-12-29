package com.trtr.bloomery;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.module.Module;
import com.trtr.process.BloomeryRules;
import com.trtr.process.KilnRules;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.ItemLike;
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
 * 块炼炉模块（docs/013 M3b 块炼铁：原理、竖炉、铁矿）。规则在 process.BloomeryRules、process.ShaftFurnace，
 * 物质与反应在 chem.IronChemistry；炉体建立在 multiblock 的扫描器和通用炉窑模型上（docs/025）。
 * 铁坯交给锻造模块（forge.Blooms）。
 */
@Module
public final class BloomeryModule {
    private static BlockBehaviour.Properties masonry() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.5F, 6.0F).sound(SoundType.STONE).noOcclusion();
    }

    // ---- blocks
    /** 出渣口：竖炉的核心，砌在炉缸一侧。炉料、铁坯、渣都记在它的方块实体上。 */
    public static final DeferredBlock<FurnaceCoreBlock> TAP_HOLE = TRTRBlocks.BLOCKS.register("bloomery_tap_hole",
            () -> new FurnaceCoreBlock(masonry().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0),
                    FurnaceCoreBlock.mouth(4, 2, 12, 9, 2),
                    () -> BloomeryModule.BLOOMERY_ENTITY.get()));
    /** 风口：砌在炉缸另一侧，风箱对着它。可以砌不止一个。 */
    public static final DeferredBlock<TuyereBlock> TUYERE = TRTRBlocks.BLOCKS.register("bloomery_tuyere",
            () -> new TuyereBlock(masonry()));
    /** 炉门：一块可以拆开的砖，取铁坯用。 */
    public static final DeferredBlock<FurnaceDoorBlock> DOOR = TRTRBlocks.BLOCKS.register("bloomery_door",
            () -> new FurnaceDoorBlock(masonry()));

    public static final DeferredItem<BlockItem> TAP_HOLE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TAP_HOLE);
    public static final DeferredItem<BlockItem> TUYERE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TUYERE);
    public static final DeferredItem<BlockItem> DOOR_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(DOOR);

    // ---- block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BloomeryBlockEntity>> BLOOMERY_ENTITY =
            TRTRBlockEntities.TYPES.register("bloomery", () -> BlockEntityType.Builder
                    .of(BloomeryBlockEntity::new, TAP_HOLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TuyereBlockEntity>> TUYERE_ENTITY =
            TRTRBlockEntities.TYPES.register("bloomery_tuyere", () -> BlockEntityType.Builder
                    .of(TuyereBlockEntity::new, TUYERE.get()).build(null));

    // ---- items
    /** 焙烧矿：成分写在组件里；不带组件的按一份焙烧过的富赤铁矿算（回收率参考值用的标准炉料）。 */
    public static final DeferredItem<Item> ROASTED_IRON_ORE = TRTRItems.ITEMS.registerItem("roasted_iron_ore", Item::new);
    /** 生铁块：含碳 4%，锻不动；可以回炉。 */
    public static final DeferredItem<Item> PIG_IRON = TRTRItems.ITEMS.registerItem("pig_iron", Item::new);
    /** 熔剂石灰：敲碎的生石灰，一块生石灰出 16 份。 */
    public static final DeferredItem<Item> LIME_FLUX = TRTRItems.ITEMS.registerItem("lime_flux", Item::new);

    /** 不带成分组件的物品的默认成分。 */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(ROASTED_IRON_ORE.get())) return BloomeryRules.richHematite();
        if (stack.is(PIG_IRON.get())) return BloomeryRules.pigIron();
        if (stack.is(LIME_FLUX.get())) return BloomeryRules.limeFlux();
        return null;
    }

    /** 一件物品，成分与该物品的默认成分不同才写组件（相同的可以堆叠）。 */
    public static ItemStack withComposition(ItemLike item, Mixture mixture) {
        ItemStack plain = new ItemStack(item);
        if (KilnRules.sameComposition(Compositions.of(plain), mixture)) {
            return plain;
        }
        plain.set(TRTRComponents.COMPOSITION.get(), Composition.of(mixture));
        return plain;
    }

    /** 能投进炉口的东西是什么；不能投返回 null。按成分判断，别的模块带成分的矿石物品同样认。 */
    public static BloomeryRules.Kind chargeKind(ItemStack stack) {
        return stack.isEmpty() ? null : BloomeryRules.kindOf(Compositions.of(stack));
    }

    /** 焙烧过的矿就是"焙烧矿"这件物品；别的带铁矿成分的物品都算生矿。 */
    public static boolean isRoasted(ItemStack stack) {
        return stack.is(ROASTED_IRON_ORE.get());
    }

    /** 选矿模块碎过、磨过的料（碎矿、精矿）：已经是碎粒，焙烧只改变成分，成分不变就不必再烧。 */
    public static boolean isGround(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    /**
     * 这件矿石进炉的还原性：焙烧矿按成分（正常是 1）；碎粒按成分，针铁矿、菱铁矿、带水的打折，磁铁矿不打折；
     * 其余（整块或敲开的生矿）一律 {@link BloomeryRules#RAW_REDUCIBILITY}。
     */
    public static double reducibility(ItemStack stack) {
        if (isGround(stack)) {
            return BloomeryRules.groundReducibility(Compositions.of(stack));
        }
        return isRoasted(stack) ? BloomeryRules.reducibility(Compositions.of(stack)) : BloomeryRules.RAW_REDUCIBILITY;
    }

    /**
     * 陶窑规则：铁矿焙烧（docs/013 铁矿）。针铁矿脱水、菱铁矿脱 CO2 再氧化、磁铁矿氧化，都成赤铁矿；
     * 结果是带成分的焙烧矿，一块对一块（整块矿石焙烧后仍是整块，敲碎见 {@link IronOreBreakingRecipe}）。
     * 已经焙烧过的不再变。地质模块的矿块、原版粗铁、选矿模块的碎矿和精矿，只要成分是铁矿都走这条。
     */
    private static final KilnRecipes.Rule ROASTING_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            // 掺了炭的矿是选矿模块磁化焙烧的配料，不归这里。
            if (chargeKind(stack) != BloomeryRules.Kind.ORE) {
                return false;
            }
            Mixture ore = Compositions.of(stack);
            if (ore.contains(com.trtr.chem.TRTRSubstances.CARBON)) {
                return false;
            }
            // 碎矿、精矿：只有焙烧会改变成分的才归这里，别的留给选矿模块的规则（硫化物焙烧等）。
            return !isGround(stack) || !KilnRules.sameComposition(ore, BloomeryRules.calcine(ore, 1500));
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            if (isRoasted(stack) || temperatureK < BloomeryRules.ROAST_K) {
                return null;
            }
            Mixture before = Compositions.of(stack);
            Mixture after = isGround(stack) ? BloomeryRules.calcine(before, temperatureK) : BloomeryRules.roast(before, temperatureK);
            // Dense lump hematite hardly changes in composition; what roasting gives it is the porosity, carried by the item.
            ItemStack roasted = withComposition(ROASTED_IRON_ORE.get(), after);
            roasted.setCount(stack.getCount());
            return roasted;
        }
    };

    /** 合成格里把整块铁矿敲成几份炉料。 */
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IronOreBreakingRecipe>> ORE_BREAKING =
            TRTRRecipes.SERIALIZERS.register("iron_ore_breaking",
                    () -> new SimpleCraftingRecipeSerializer<>(IronOreBreakingRecipe::new));

    public static void init(IEventBus modBus) {
        // Substances are looked up by id when item components are decoded, so they must exist before any world loads.
        IronChemistry.substances();
        Compositions.registerDefault(BloomeryModule::defaultComposition);
        KilnRecipes.register(ROASTING_RULE);
    }

    private BloomeryModule() {}
}
