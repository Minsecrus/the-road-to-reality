package com.trtr.life;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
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
 * 地里长的东西一路接到人身上（docs/020）：筛粉箱把面粉分成白面、次粉、麸皮，树桩和割口记在林子的账上（{@link Woodland}），
 * 玻璃房里的冷热见 {@link Greenhouses}。
 */
@Module
public final class LifeWorks {
    private static final DeferredRegister.Blocks B = TRTRBlocks.BLOCKS;
    private static final DeferredRegister.Items I = TRTRItems.ITEMS;
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);

    /** 区块里动过的树和割口（{@link Woodland}），稀疏。 */
    public static final Supplier<AttachmentType<Woodland.Map>> WOODLAND = ATTACHMENTS.register("woodland",
            () -> AttachmentType.builder(Woodland.Map::new).serialize(Woodland.Map.CODEC, map -> !map.isEmpty()).build());

    /** 打过鱼的水里还剩多少鱼（{@link Fisheries}），稀疏。 */
    public static final Supplier<AttachmentType<Fisheries.Stock>> FISH = ATTACHMENTS.register("fish",
            () -> AttachmentType.builder(() -> new Fisheries.Stock(com.trtr.process.Fishery.NATURAL_KG, 0)).serialize(Fisheries.Stock.CODEC).build());

    // —— 磨
    public static final DeferredItem<Item> WHITE_FLOUR = I.registerItem("white_flour", Item::new);
    public static final DeferredItem<Item> MIDDLINGS = I.registerItem("middlings", Item::new);
    public static final DeferredItem<Item> BRAN = I.registerItem("bran", Item::new);
    public static final DeferredBlock<Bolter> BOLTER = B.register("bolter", () -> new Bolter(BlockBehaviour.Properties.of()
            .mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> BOLTER_ITEM = I.registerSimpleBlockItem(BOLTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Bolter.Box>> BOLTER_ENTITY =
            TRTRBlockEntities.TYPES.register("bolter", () -> BlockEntityType.Builder.of(Bolter.Box::new, BOLTER.get()).build(null));

    // —— 林
    public static final DeferredBlock<CoppiceStoolBlock> COPPICE_STOOL = B.register("coppice_stool", () -> new CoppiceStoolBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion()
                    .randomTicks().pushReaction(PushReaction.DESTROY)));

    // —— 发酵：酒、醋、奶酪都在酿缸里（Crock），菌按 process.Culture 长
    public static final DeferredItem<Item> ALE = I.registerItem("ale", Item::new, new Item.Properties().stacksTo(16)
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(1).saturationModifier(0.1F).alwaysEdible()
                    .usingConvertsTo(net.minecraft.world.item.Items.GLASS_BOTTLE).build()));
    public static final DeferredItem<Item> VINEGAR = I.registerItem("vinegar", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> YEAST = I.registerItem("yeast", Item::new);
    public static final DeferredItem<Item> SPENT_GRAIN = I.registerItem("spent_grain", Item::new);
    public static final DeferredItem<Item> WHEY = I.registerItem("whey", Item::new);
    /** 腌菜：盐、乳酸菌、隔绝空气，在同一口缸里（{@link Crock}、{@link com.trtr.process.Culture#PICKLE}）。 */
    public static final DeferredItem<Item> PICKLES = I.registerItem("pickles", Item::new, new Item.Properties()
            .food(new net.minecraft.world.food.FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).build()));
    /** 腌得的菜：叶菜、块根这些水多的。豆、粮食不腌。 */
    public static final net.minecraft.tags.TagKey<Item> PICKLING_GREENS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "pickling_greens"));
    public static final DeferredBlock<Crock> CROCK = B.register("brewing_crock", () -> new Crock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.5F).sound(SoundType.DECORATED_POT).noOcclusion()));
    public static final DeferredItem<BlockItem> CROCK_ITEM = I.registerSimpleBlockItem(CROCK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Crock.Pot>> CROCK_ENTITY =
            TRTRBlockEntities.TYPES.register("brewing_crock", () -> BlockEntityType.Builder.of(Crock.Pot::new, CROCK.get()).build(null));
    /** 吃了会闹肚子的：1～3 档，看不出来（{@link com.trtr.process.Culture#SICKENS}）。 */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> GERMS =
            com.trtr.TRTRComponents.COMPONENTS.registerComponentType("germs", builder -> builder.persistent(com.mojang.serialization.Codec.intRange(1, 3))
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));

    public static final DeferredBlock<YoungTreeBlock> YOUNG_TREE = B.register("young_tree", () -> new YoungTreeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).strength(1.0F).sound(SoundType.WOOD).noOcclusion()
                    .randomTicks().pushReaction(PushReaction.DESTROY)));

    /** 有一行说明的物品（tooltip.trtr.&lt;id&gt;，由 generate_x_life_grown_data.py 写）。 */
    public static final java.util.Set<String> DESCRIBED = java.util.Set.of("heating_pipe", "bolter", "white_flour", "middlings", "bran",
            "brewing_crock", "ale", "vinegar", "yeast", "spent_grain", "whey", "pickles");

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        Tallow.init();
        // A starter has to be kept alive; the ale keeps for its alcohol, as cheese does for its salt.
        Perishables.register(YEAST, com.trtr.process.Freshness.Kind.FRESH);
        Perishables.register(WHEY, com.trtr.process.Freshness.Kind.FRESH);
        Perishables.register(ALE, com.trtr.process.Freshness.Kind.DRIED);
        // 腌菜靠盐和酸放得住，和腌肉一个道理。
        Perishables.register(PICKLES, com.trtr.process.Freshness.Kind.SALTED);
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, BOLTER_ENTITY.get(), (box, side) -> new com.trtr.fluid.ItemPort(box)));
    }

    private LifeWorks() {}
}
