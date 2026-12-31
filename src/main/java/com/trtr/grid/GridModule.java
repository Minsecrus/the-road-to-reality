package com.trtr.grid;

import java.util.Locale;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.electric.SwitchBlock;
import com.trtr.module.Module;
import com.trtr.process.Conductors;
import com.trtr.process.PowerLines;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 架空输电线（docs/041）：木杆、铁塔、瓷套管、线卷、油断路器。规则在 process.PowerLines，状态在 {@link LineData}。 */
@Module
public final class GridModule {
    /** 灌油断路器的油。早期用树脂油、植物油，后来用矿物油；石油模块把变压器油加进这个标签。 */
    public static final TagKey<Item> INSULATING_OIL = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "insulating_oil"));

    /** 线路旁边有人时，让它的各个终端保持加载（{@link LineData#keepLoaded}）。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_KEEP_LOADED =
            GameRules.register("trtrPowerLinesKeepLoaded", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    public static final DeferredBlock<SupportBlock.PoleHead> POLE_HEAD = block("pole_crossarm", () -> new SupportBlock.PoleHead(wood()));
    public static final DeferredBlock<MastBlock> POLE = block("utility_pole", () -> new MastBlock(wood(), Block.box(5, 0, 5, 11, 16, 11), POLE_HEAD));
    /** 铁塔四条腿中间是空的，人走得过去，也从里面爬上去。 */
    public static final DeferredBlock<SupportBlock.TowerHead> TOWER_HEAD = block("tower_crossarm", () -> new SupportBlock.TowerHead(steel().noCollission()));
    public static final DeferredBlock<MastBlock> TOWER = block("lattice_mast",
            () -> new MastBlock(steel().noCollission(), Block.box(2, 0, 2, 14, 16, 14), TOWER_HEAD));
    public static final DeferredBlock<SupportBlock.Bushing> BUSHING = block("line_bushing",
            () -> new SupportBlock.Bushing(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5F).sound(SoundType.DECORATED_POT).noOcclusion()));
    public static final DeferredBlock<SwitchBlock> OIL_BREAKER = block("oil_circuit_breaker",
            () -> new SwitchBlock(steel(), OilBreakerBlockEntity.Kind.OIL_BREAKER, Block.box(1, 0, 1, 15, 16, 15), OilBreakerBlockEntity::new));

    public static final DeferredItem<Item> CONDUCTOR_COIL = TRTRItems.ITEMS.registerItem("conductor_coil", Item::new);
    public static final DeferredItem<Item> STEEL_CORED_COIL = TRTRItems.ITEMS.registerItem("steel_cored_coil", Item::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SupportBlockEntity>> SUPPORT_ENTITY = TRTRBlockEntities.TYPES.register(
            "line_support", () -> BlockEntityType.Builder.of(SupportBlockEntity::new, POLE_HEAD.get(), TOWER_HEAD.get(), BUSHING.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OilBreakerBlockEntity>> OIL_BREAKER_ENTITY = TRTRBlockEntities.TYPES.register(
            "oil_circuit_breaker", () -> BlockEntityType.Builder.of(OilBreakerBlockEntity::new, OIL_BREAKER.get()).build(null));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CoilRecipe>> COIL_DRAWING =
            TRTRRecipes.SERIALIZERS.register("coil_drawing", () -> new SimpleCraftingRecipeSerializer<>(CoilRecipe::new));

    public static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, GridModule::tooltip);
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (BLOCKS.stream().anyMatch(block -> stack.is(block.asItem()))) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(CONDUCTOR_COIL.get()) || stack.is(STEEL_CORED_COIL.get())) {
            Mixture metal = Compositions.of(stack);
            event.getToolTip().add(Component.translatable("tooltip.trtr.conductor_coil", PowerLines.METRES_PER_COIL).withStyle(ChatFormatting.GRAY));
            if (metal.isEmpty()) return;
            PowerLines.Conductor conductor = PowerLines.Conductor.of(metal);
            event.getToolTip().add(Component.translatable("tooltip.trtr.conductor_line", Component.translatable("conductor.trtr." + conductor.name().toLowerCase(Locale.ROOT)),
                    String.format(Locale.ROOT, "%.1f", Conductors.wireOhm(Conductors.relativeResistance(metal)) * 100),
                    Math.round(PowerLines.longestSpan(conductor, PowerLines.MAX_ICE_MM))).withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    private static final java.util.List<DeferredBlock<?>> BLOCKS = java.util.List.of(POLE_HEAD, POLE, TOWER_HEAD, TOWER, BUSHING, OIL_BREAKER);

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(2.0F).sound(SoundType.WOOD).noOcclusion();
    }

    private static BlockBehaviour.Properties steel() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL).noOcclusion();
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private GridModule() {}
}
