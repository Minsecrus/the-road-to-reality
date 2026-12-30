package com.trtr.lime;

import java.util.function.Supplier;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 镁砖（docs/013 炉体耐温"镁砖、白云石砖 2100 K，碱性"；docs/017 耐火表）。路线是海水镁砂：
 * 苦卤（海水里的 MgCl₂）加熟石灰，Mg(OH)₂ 不溶而沉下（容器里的水溶液反应 {@code magnesia_precipitation}）；
 * 刮出来的"氢氧化镁"进陶窑烧成镁砂（{@code magnesia_calcination}，≥ 620 K），三份镁砂一份黏土成镁砖坯，1700 K 烧成镁砖。
 * 镁砖块和白云石砖块同列第五级、碱性炉衬。白云石砖吸潮粉化，镁砖不（正文写的是两者都会；这里只做了镁砖不粉化的一半：
 * 两者都还没有吸潮机制）。
 */
@Module
public final class Magnesia {
    public static final Substance MAGNESIUM_HYDROXIDE = TRTRSubstances.defineIfAbsent("magnesium_hydroxide", "Mg(OH)2",
            Double.NaN, Double.NaN, 0xf6f6f2, 2.34);
    public static final Substance MAGNESIUM_OXIDE = TRTRSubstances.defineIfAbsent("magnesium_oxide", "MgO", 3125, 3870, 0xf4f4f0, 3.58);

    /** MgCl₂ + Ca(OH)₂ → Mg(OH)₂↓ + CaCl₂：苦卤加石灰乳，海水镁砂的头一步。 */
    public static final Reaction PRECIPITATION = Reaction.of("magnesia_precipitation")
            .reactant(FluidSubstances.MAGNESIUM_CHLORIDE, 1).reactant(TRTRSubstances.CALCIUM_HYDROXIDE, 1)
            .product(MAGNESIUM_HYDROXIDE, 1).product(FluidSubstances.CALCIUM_CHLORIDE, 1).build();
    public static final double CALCINE_K = 620;
    /** Mg(OH)₂ → MgO + H₂O，620 K 以上。 */
    public static final Reaction CALCINATION = Reaction.of("magnesia_calcination")
            .reactant(MAGNESIUM_HYDROXIDE, 1).product(MAGNESIUM_OXIDE, 1).product(TRTRSubstances.WATER, 1)
            .condition(new Reaction.Condition(CALCINE_K, Double.MAX_VALUE, null)).build();
    /** 一件氢氧化镁、一件镁砂各多少 mol。 */
    public static final double MOL_PER_ITEM = 1.0;
    public static final double BRICK_FIRING_K = 1700;

    public static final DeferredItem<Item> MAGNESIUM_HYDROXIDE_ITEM = TRTRItems.ITEMS.registerItem("magnesium_hydroxide", Item::new);
    public static final DeferredItem<Item> MAGNESIA = TRTRItems.ITEMS.registerItem("magnesia", Item::new);
    public static final DeferredItem<Item> RAW_MAGNESIA_BRICK = TRTRItems.ITEMS.registerItem("raw_magnesia_brick", Item::new);
    public static final DeferredItem<Item> MAGNESIA_BRICK = TRTRItems.ITEMS.registerItem("magnesia_brick", Item::new);
    public static final DeferredBlock<Block> MAGNESIA_BRICKS = TRTRBlocks.BLOCKS.register("magnesia_bricks",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(3.0F, 6.0F)
                    .sound(SoundType.STONE).requiresCorrectToolForDrops()));
    public static final DeferredItem<BlockItem> MAGNESIA_BRICKS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(MAGNESIA_BRICKS);

    public static void init(IEventBus modBus) {
        FluidReactions.append(PRECIPITATION);
        com.trtr.process.KilnRules.registerReaction(CALCINATION);
        // 沉淀里每 1 mol Mg(OH)₂ 刮出一件"氢氧化镁"。
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(MAGNESIUM_HYDROXIDE, MAGNESIUM_HYDROXIDE_ITEM, MOL_PER_ITEM);
        Compositions.registerDefault(stack -> stack.is(MAGNESIUM_HYDROXIDE_ITEM.get())
                ? com.trtr.chem.Mixture.of(293, MAGNESIUM_HYDROXIDE, MOL_PER_ITEM)
                : stack.is(MAGNESIA.get()) ? com.trtr.chem.Mixture.of(293, MAGNESIUM_OXIDE, MOL_PER_ITEM) : null);
        KilnRecipes.register(firing(MAGNESIUM_HYDROXIDE_ITEM, MAGNESIA, CALCINE_K));
        KilnRecipes.register(firing(RAW_MAGNESIA_BRICK, MAGNESIA_BRICK, BRICK_FIRING_K));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Magnesia::tooltip);
    }

    private static final java.util.Set<String> DESCRIBED = java.util.Set.of("magnesium_hydroxide", "magnesia", "raw_magnesia_brick",
            "magnesia_bricks");

    private static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(com.trtr.TRTR.MODID) && DESCRIBED.contains(id.getPath())) {
            event.getToolTip().add(net.minecraft.network.chat.Component.translatable("tooltip.trtr." + id.getPath())
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private static KilnRecipes.Rule firing(Supplier<Item> raw, Supplier<Item> fired, double temperatureK) {
        return new KilnRecipes.Rule() {
            @Override public boolean accepts(ItemStack stack) {
                return stack.is(raw.get());
            }

            @Override public ItemStack result(ItemStack stack, double kiln) {
                return kiln >= temperatureK ? new ItemStack(fired.get(), stack.getCount()) : null;
            }
        };
    }

    private Magnesia() {}
}
