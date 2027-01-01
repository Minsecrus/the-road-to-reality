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

    /** 有一行说明的物品（tooltip.trtr.&lt;id&gt;，由 generate_x_life_grown_data.py 写）。 */
    public static final java.util.Set<String> DESCRIBED = java.util.Set.of("heating_pipe", "bolter", "white_flour", "middlings", "bran");

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        modBus.addListener((net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent event) -> event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, BOLTER_ENTITY.get(), (box, side) -> new com.trtr.fluid.ItemPort(box)));
    }

    private LifeWorks() {}
}
