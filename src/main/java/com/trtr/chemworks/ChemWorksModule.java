package com.trtr.chemworks;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.life.LifeModule;
import com.trtr.life.Quern;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.power.PowerRecipes;
import com.trtr.process.CementRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M4b 模块（docs/014 M4b）。目前只有水泥与混凝土一节：生料 → 回转窑熟料 → 磨细加石膏成水泥 → 浇筑、硬化、承重。
 * 规则在 process.CementRules。
 */
@Module
public final class ChemWorksModule {
    // ---- 物品
    /** 配好未磨的水泥生料；磨盘磨成生料粉才能进窑。 */
    public static final DeferredItem<Item> CEMENT_RAW_MIX = TRTRItems.ITEMS.registerItem("cement_raw_mix", Item::new);
    public static final DeferredItem<Item> CEMENT_RAW_MEAL = TRTRItems.ITEMS.registerItem("cement_raw_meal", Item::new);
    /** 熟料：带成分组件。 */
    public static final DeferredItem<Item> CEMENT_CLINKER = TRTRItems.ITEMS.registerItem("cement_clinker", Item::new);
    public static final DeferredItem<Item> GROUND_CLINKER = TRTRItems.ITEMS.registerItem("ground_clinker", Item::new);
    public static final DeferredItem<Item> CEMENT = TRTRItems.ITEMS.registerItem("cement", Item::new);
    public static final DeferredItem<Item> REINFORCING_BAR = TRTRItems.ITEMS.registerItem("reinforcing_bar", Item::new);

    // ---- 方块
    public static final DeferredBlock<MachineBlock> CEMENT_KILN = block("cement_kiln", () -> new MachineBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn(),
            Block.box(0, 0, 0, 16, 16, 16), CementKilnBlockEntity::new));
    public static final DeferredBlock<Block> FORMWORK = block("formwork", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredBlock<FreshConcreteBlock> FRESH_CONCRETE = block("fresh_concrete",
            () -> new FreshConcreteBlock(fresh(), () -> ChemWorksModule.CAST_CONCRETE.get()));
    public static final DeferredBlock<FreshConcreteBlock> FRESH_REINFORCED_CONCRETE = block("fresh_reinforced_concrete",
            () -> new FreshConcreteBlock(fresh(), () -> ChemWorksModule.REINFORCED_CONCRETE.get()));
    public static final DeferredBlock<CastConcreteBlock> CAST_CONCRETE = block("cast_concrete",
            () -> new CastConcreteBlock(cast(3.0F, 9.0F), false));
    public static final DeferredBlock<CastConcreteBlock> REINFORCED_CONCRETE = block("reinforced_concrete",
            () -> new CastConcreteBlock(cast(5.0F, 20.0F), true));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CementKilnBlockEntity>> CEMENT_KILN_ENTITY =
            TRTRBlockEntities.TYPES.register("cement_kiln", () -> BlockEntityType.Builder
                    .of(CementKilnBlockEntity::new, CEMENT_KILN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FreshConcreteBlockEntity>> FRESH_CONCRETE_ENTITY =
            TRTRBlockEntities.TYPES.register("fresh_concrete", () -> BlockEntityType.Builder
                    .of(FreshConcreteBlockEntity::new, FRESH_CONCRETE.get(), FRESH_REINFORCED_CONCRETE.get()).build(null));

    /** 一块石膏岩磨出的石膏粉。 */
    public static final int GYPSUM_PER_ROCK = 10;

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("cement_raw_mix", "cement_raw_meal", "cement_clinker", "ground_clinker",
            "cement_kiln", "formwork", "fresh_concrete", "fresh_reinforced_concrete", "cast_concrete", "reinforced_concrete");

    private static BlockBehaviour.Properties fresh() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.6F).sound(SoundType.MUD);
    }

    private static BlockBehaviour.Properties cast(float strength, float resistance) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(strength, resistance).sound(SoundType.STONE);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static boolean isGypsumRock(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(GYPSUM_ROCK);
    }

    private static final ResourceLocation GYPSUM_ROCK = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "gypsum_rock");

    public static void init(IEventBus modBus) {
        CementRules.all();
        Compositions.registerDefault(stack -> stack.is(CEMENT_RAW_MIX.get()) || stack.is(CEMENT_RAW_MEAL.get())
                ? CementRules.rawMix() : null);
        PowerRecipes.registerMilling(stack -> stack.is(CEMENT_RAW_MIX.get()) ? new ItemStack(CEMENT_RAW_MEAL.get()) : null);
        PowerRecipes.registerMilling(stack -> stack.is(CEMENT_CLINKER.get()) ? new ItemStack(GROUND_CLINKER.get()) : null);
        PowerRecipes.registerMilling(stack -> isGypsumRock(stack)
                ? new ItemStack(LifeModule.GYPSUM_POWDER.get(), GYPSUM_PER_ROCK) : null);
        Quern.register(() -> BuiltInRegistries.ITEM.get(GYPSUM_ROCK),
                () -> new ItemStack(LifeModule.GYPSUM_POWDER.get(), GYPSUM_PER_ROCK));
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, CEMENT_KILN_ENTITY.get(), (entity, side) -> entity));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private ChemWorksModule() {}
}
