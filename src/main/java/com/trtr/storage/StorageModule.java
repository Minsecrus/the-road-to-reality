package com.trtr.storage;

import java.util.function.Supplier;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 收纳与取料（docs/053）：置物架、周转箱，以及玩家的工作台怎么用上旁边存着的料（{@link Nearby}）。谁留着什么记在 settler.Stockroom。 */
@Module
public final class StorageModule {
    public static final DeferredBlock<ShelfBlock> SHELF = TRTRBlocks.BLOCKS.register("storage_shelf",
            () -> new ShelfBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.6F).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredItem<BlockItem> SHELF_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SHELF);
    public static final Supplier<BlockEntityType<ShelfBlockEntity>> SHELF_ENTITY = TRTRBlockEntities.TYPES.register("storage_shelf",
            () -> BlockEntityType.Builder.of(ShelfBlockEntity::new, SHELF.get()).build(null));

    public static final DeferredBlock<ToteBlock> TOTE = TRTRBlocks.BLOCKS.register("tote",
            () -> new ToteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion().ignitedByLava()));
    public static final DeferredItem<ToteItem> TOTE_ITEM = TRTRItems.ITEMS.registerItem("tote", properties -> new ToteItem(TOTE.get(), properties),
            new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    public static final Supplier<BlockEntityType<ToteBlockEntity>> TOTE_ENTITY = TRTRBlockEntities.TYPES.register("tote",
            () -> BlockEntityType.Builder.of(ToteBlockEntity::new, TOTE.get()).build(null));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ToteLabel>> TOTE_LABEL = TRTRComponents.COMPONENTS.registerComponentType("tote_label",
            builder -> builder.persistent(ToteLabel.CODEC).networkSynchronized(ToteLabel.STREAM_CODEC));

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SHELF_ENTITY.get(), (shelf, side) -> new InvWrapper(shelf));
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TOTE_ENTITY.get(), (tote, side) -> tote.sealed() ? null : new InvWrapper(tote));
        });
        modBus.addListener(StockNotes::register);
    }

    private StorageModule() {}
}
