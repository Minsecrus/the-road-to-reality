package com.trtr.bloomery;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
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
import net.minecraft.world.item.Items;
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
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.5F, 6.0F).sound(SoundType.STONE);
    }

    // ---- blocks
    /** 出渣口：竖炉的核心，砌在炉缸一侧。炉料、铁坯、渣都记在它的方块实体上。 */
    public static final DeferredBlock<FurnaceCoreBlock> TAP_HOLE = TRTRBlocks.BLOCKS.register("bloomery_tap_hole",
            () -> new FurnaceCoreBlock(masonry().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0),
                    () -> BloomeryModule.BLOOMERY_ENTITY.get()));
    /** 风口：砌在炉缸另一侧，风箱对着它。可以砌不止一个。 */
    public static final DeferredBlock<TuyereBlock> TUYERE = TRTRBlocks.BLOCKS.register("bloomery_tuyere",
            () -> new TuyereBlock(masonry()));
    /** 炉门：一块可以拆开的砖，取铁坯用。 */
    public static final DeferredBlock<FurnaceDoorBlock> DOOR = TRTRBlocks.BLOCKS.register("bloomery_door",
            () -> new FurnaceDoorBlock(masonry()));
    /** 沼铁矿壳：沼泽浅水底下的一层，挖走后在水下慢慢长回来。 */
    public static final DeferredBlock<BogIronBlock> BOG_IRON_CRUST = TRTRBlocks.BLOCKS.register("bog_iron_crust",
            () -> new BogIronBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(0.8F)
                    .sound(SoundType.MUD).randomTicks()));

    public static final DeferredItem<BlockItem> TAP_HOLE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TAP_HOLE);
    public static final DeferredItem<BlockItem> TUYERE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TUYERE);
    public static final DeferredItem<BlockItem> DOOR_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(DOOR);
    public static final DeferredItem<BlockItem> BOG_IRON_CRUST_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(BOG_IRON_CRUST);

    // ---- block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BloomeryBlockEntity>> BLOOMERY_ENTITY =
            TRTRBlockEntities.TYPES.register("bloomery", () -> BlockEntityType.Builder
                    .of(BloomeryBlockEntity::new, TAP_HOLE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TuyereBlockEntity>> TUYERE_ENTITY =
            TRTRBlockEntities.TYPES.register("bloomery_tuyere", () -> BlockEntityType.Builder
                    .of(TuyereBlockEntity::new, TUYERE.get()).build(null));

    // ---- items
    /** 沼铁矿结核：针铁矿，含磷。 */
    public static final DeferredItem<Item> BOG_IRON_NODULE = TRTRItems.ITEMS.registerItem("bog_iron_nodule", Item::new);
    /** 焙烧矿：成分写在组件里；不带组件的按焙烧过的富赤铁矿算。 */
    public static final DeferredItem<Item> ROASTED_IRON_ORE = TRTRItems.ITEMS.registerItem("roasted_iron_ore", Item::new);
    /** 生铁块：含碳 4%，锻不动；可以回炉。 */
    public static final DeferredItem<Item> PIG_IRON = TRTRItems.ITEMS.registerItem("pig_iron", Item::new);
    /** 熔剂石灰：敲碎的生石灰，一块生石灰出 16 份。 */
    public static final DeferredItem<Item> LIME_FLUX = TRTRItems.ITEMS.registerItem("lime_flux", Item::new);

    /** 不带成分组件的物品的默认成分。 */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(Items.RAW_IRON)) return BloomeryRules.rawHematite();
        if (stack.is(BOG_IRON_NODULE.get())) return BloomeryRules.bogIron();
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

    /**
     * 陶窑规则：铁矿焙烧（docs/013 铁矿）。针铁矿脱水、菱铁矿脱 CO2 再氧化、磁铁矿氧化，都成赤铁矿；
     * 结果是带成分的焙烧矿。已经焙烧过的不再变。
     */
    private static final KilnRecipes.Rule ROASTING_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return chargeKind(stack) == BloomeryRules.Kind.ORE;
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            Mixture after = BloomeryRules.roast(before, temperatureK);
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack roasted = withComposition(ROASTED_IRON_ORE.get(), after);
            roasted.setCount(stack.getCount());
            return roasted;
        }
    };

    public static void init(IEventBus modBus) {
        // Substances are looked up by id when item components are decoded, so they must exist before any world loads.
        IronChemistry.substances();
        Compositions.registerDefault(BloomeryModule::defaultComposition);
        KilnRecipes.register(ROASTING_RULE);
    }

    private BloomeryModule() {}
}
