package com.trtr.bronze;

import java.util.OptionalDouble;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.ToolAssemblyRecipe;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.process.BronzeSmelting;
import com.trtr.process.Crucible;
import com.trtr.process.KilnRules;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M2c 青铜（docs/012 第六节）：砂锡与锡、作为计算结果的青铜、砷铜、陶罐。
 * 青铜没有自己的工具物品：铜工具头和铜工具带着含锡的成分，硬度、耐久、速度、名称都由成分算出。
 */
@Module
public final class BronzeModule {
    /** 砂锡：筛子在沙砾河床淘出的锡石。 */
    public static final DeferredItem<Item> TIN_CONCENTRATE = TRTRItems.ITEMS.registerItem("tin_concentrate", Item::new);
    public static final DeferredItem<Item> TIN_INGOT = TRTRItems.ITEMS.registerItem("tin_ingot", Item::new);
    /** 青铜锭：成分随炉次，带成分组件。 */
    public static final DeferredItem<Item> BRONZE_INGOT = TRTRItems.ITEMS.registerItem("bronze_ingot", Item::new);
    public static final DeferredItem<Item> TENNANTITE_CHUNK = TRTRItems.ITEMS.registerItem("tennantite_chunk", Item::new);
    public static final DeferredItem<Item> RAW_JAR = TRTRItems.ITEMS.registerItem("raw_jar", Item::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<JarItem> JAR = TRTRItems.ITEMS.registerItem("jar", JarItem::new,
            new Item.Properties().stacksTo(16));

    /** 砷黝铜矿：硫化带上部的含砷铜矿。 */
    /** 一罐木焦油：封严的柴堆脚下的陶罐接的。物料，不展开有机化学（ADR-004）。用完罐子还回来。 */
    public static final DeferredItem<Item> WOOD_TAR = TRTRItems.ITEMS.registerItem("wood_tar", properties -> new Item(properties) {
        // 陶罐此刻还没登记完，不能写进 Properties.craftRemainder：用到时再取。
        @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }
        @Override public ItemStack getCraftingRemainingItem(ItemStack stack) { return new ItemStack(JAR.get()); }
    }, new Item.Properties().stacksTo(16));
    /** 失蜡法（docs/020 六）：蜂蜡雕的钟模、裹了泥的钟范坯；烧成的钟范是 CastShape.BELL 的陶范，只浇一次。 */
    public static final DeferredItem<Item> BELL_WAX_MODEL = TRTRItems.ITEMS.registerItem("bell_wax_model", Item::new,
            new Item.Properties().stacksTo(16));
    /** 浇坏的钟：不是钟青铜（锡 20～25%），敲不响，只能回炉。成分随炉次。 */
    public static final DeferredItem<Item> DULL_BELL = TRTRItems.ITEMS.registerItem("dull_bell", Item::new,
            new Item.Properties().stacksTo(1));
    /** 钟青铜：锡 20～25%（docs/012 青铜表 22% 一行）。 */
    public static final double BELL_MIN_TIN = 20;
    public static final double BELL_MAX_TIN = 25;

    public static boolean isBellMetal(Mixture metal) {
        double tin = MaterialProperties.weightPercent(metal, Element.SN);
        return CopperAlloy.isBronze(metal) && tin >= BELL_MIN_TIN && tin <= BELL_MAX_TIN;
    }

    public static final DeferredBlock<Block> TENNANTITE_ORE = TRTRBlocks.BLOCKS.registerSimpleBlock("tennantite_ore",
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(2.0F).sound(SoundType.STONE));
    public static final DeferredItem<BlockItem> TENNANTITE_ORE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TENNANTITE_ORE);

    /** 陶罐里的水，mB。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> JAR_WATER =
            TRTRComponents.COMPONENTS.registerComponentType("jar_water",
                    builder -> builder.persistent(Codec.intRange(0, JarItem.CAPACITY_MB)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 能淘出砂锡的河床方块。 */
    public static final TagKey<Block> PLACER_BED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "placer_bed"));

    public static final double H_TENNANTITE = 4.0;
    public static final double BRONZE_INGOT_TIN_MOL = 1;

    public static void init(IEventBus modBus) {
        BronzeSubstances.all();
        Crucible.setReactions(BronzeSmelting.crucibleRegistry(Crucible.reactions()));
        Crucible.registerMetalPhase(BronzeSubstances.COPPER_ARSENIDE);
        Crucible.setLiquidus(CopperAlloy::liquidus);

        Compositions.registerDefault(BronzeModule::defaultComposition);
        CrucibleFurnaceBlockEntity.registerChargeable(stack -> stack.is(TIN_CONCENTRATE.get())
                || stack.is(TIN_INGOT.get()) || stack.is(BRONZE_INGOT.get()) || stack.is(DULL_BELL.get()));
        CrucibleFurnaceBlockEntity.registerCastResult(BronzeModule::castResult);
        ToolAssemblyRecipe.registerFinisher(BronzeModule::finish);

        RockHardness.registerTool(tool -> TRTRItems.isCopperTool(tool)
                ? OptionalDouble.of(CopperAlloy.hardness(Compositions.of(tool), Compositions.workHardening(tool)))
                : OptionalDouble.empty());
        RockHardness.registerSpeedFactor(BronzeModule::speedCorrection);
        RockHardness.registerRock(state -> state.is(TENNANTITE_ORE.get())
                ? OptionalDouble.of(H_TENNANTITE) : OptionalDouble.empty());

        KilnRecipes.register(new JarFiring());
        // 青铜模块自己的里程碑：浇出钟（或哑钟）也证明会铸青铜，CivTriggers 只认 trtr:civ/bronze_castings 里的物品。
        KilnRecipes.register(new ArsenicalRoasting());
    }

    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(TIN_CONCENTRATE.get())) {
            return BronzeSmelting.tinConcentrate();
        }
        if (stack.is(TIN_INGOT.get())) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.TIN, Compositions.INGOT_MOL);
        }
        if (stack.is(BRONZE_INGOT.get())) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, Compositions.INGOT_MOL - BRONZE_INGOT_TIN_MOL)
                    .plus(TRTRSubstances.TIN, BRONZE_INGOT_TIN_MOL);
        }
        if (stack.is(TENNANTITE_CHUNK.get())) {
            return BronzeSmelting.tennantiteOre();
        }
        return null;
    }

    /** 锡液浇锡锭；青铜液浇青铜锭和带青铜名称的工具头。其余交还给默认规则。 */
    private static ItemStack castResult(TRTRItems.CastShape shape, Mixture poured) {
        if (shape == TRTRItems.CastShape.BELL) {
            // 钟青铜才敲得响：浇出原版的钟；别的合金浇出一口哑钟，成分还在，回炉重来。
            return isBellMetal(poured) ? new ItemStack(net.minecraft.world.item.Items.BELL)
                    : Compositions.with(DULL_BELL.get(), poured);
        }
        if (shape == TRTRItems.CastShape.INGOT) {
            if (MaterialProperties.weightPercent(poured, Element.SN) >= BronzeSmelting.TIN_INGOT_GRADE_PERCENT - 1e-9) {
                return new ItemStack(TIN_INGOT.get());
            }
            return CopperAlloy.isBronze(poured) ? Compositions.with(BRONZE_INGOT.get(), poured) : null;
        }
        if (!CopperAlloy.isBronze(poured)) {
            return null;
        }
        ItemStack head = Compositions.with(shape.head(), poured);
        head.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.bronze_" + shape.key() + "_head"));
        return head;
    }

    /** 组装时按合金重算耐久；青铜成品改名。纯铜的结果与默认相同。 */
    private static ItemStack finish(ItemStack tool) {
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofTool(tool);
        if (shape == null || !tool.has(TRTRComponents.COMPOSITION.get())) {
            return tool;
        }
        Mixture metal = Compositions.of(tool);
        tool.set(DataComponents.MAX_DAMAGE, CopperAlloy.durability(metal, shape.toolFactor()));
        if (CopperAlloy.isBronze(metal)) {
            tool.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.bronze_" + shape.key()));
        }
        return tool;
    }

    /**
     * 采掘钩子已经给铜工具乘了铜的速度系数（铜族基础速度 5.0 写在工具上）。
     * 这里乘上合金速度与它的比值，使总速度等于 docs/017 的合金速度。
     */
    private static double speedCorrection(ItemStack tool) {
        if (!TRTRItems.isCopperTool(tool)) {
            return 1.0;
        }
        Mixture metal = Compositions.of(tool);
        int worked = Compositions.workHardening(tool);
        double copper = CopperAlloy.COPPER_BASE_SPEED * MaterialProperties.copperSpeedFactor(metal, worked);
        return copper <= 0 ? 1.0 : CopperAlloy.speed(metal, worked) / copper;
    }

    /** 陶罐坯烧到土器（≥ 1050 K）成陶罐。 */
    private static final class JarFiring implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(RAW_JAR.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW ? null
                    : new ItemStack(JAR.get(), stack.getCount());
        }
    }

    /** 含砷黝铜矿的碎矿、精矿：焙烧脱硫，大部分砷成砒霜随烟走。 */
    private static final class ArsenicalRoasting implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return (stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get()))
                    && BronzeSmelting.isArsenical(Compositions.of(stack));
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            Mixture after = BronzeSmelting.roast(before, temperatureK);
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = stack.copy();
            fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
            return fired;
        }
    }

    private BronzeModule() {}
}
