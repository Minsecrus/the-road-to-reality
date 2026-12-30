package com.trtr.haulage;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 运输（docs/018 固体物流）：背篓、牛车、蒸汽机车。
 * 车是实体（本包），模型是方块模型（assets/trtr/models/block/haulage_*），由 client 子包画出来。
 */
@Module
public final class HaulageModule {
    // —— 背篓 ——
    public static final DeferredItem<BackBasketItem> BACK_BASKET = TRTRItems.ITEMS.registerItem("back_basket", BackBasketItem::new,
            new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));

    private static final java.util.Set<String> HINTS = java.util.Set.of("back_basket");

    public static void init(IEventBus modBus) {
        modBus.addListener(HaulagePayloads::register);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private HaulageModule() {}
}
