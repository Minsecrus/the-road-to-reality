package com.trtr.haulage;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 运输（docs/018 固体物流）：背篓、牛车、蒸汽机车。
 * 车是实体（本包），模型是方块模型（assets/trtr/models/block/haulage_*），由 client 子包画出来。
 */
@Module
public final class HaulageModule {
    // —— 背篓 ——
    public static final DeferredItem<BackBasketItem> BACK_BASKET = TRTRItems.ITEMS.registerItem("back_basket", BackBasketItem::new,
            new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));

    // —— 牛车 ——
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<OxCart>> OX_CART = ENTITIES.register("ox_cart",
            () -> EntityType.Builder.<OxCart>of(OxCart::new, MobCategory.MISC).sized(1.5F, 1.3F).clientTrackingRange(10)
                    // two on the bench at the front of the bed
                    .passengerAttachments(new Vec3(0.3, 0.95, 0.6), new Vec3(-0.3, 0.95, 0.6)).build("ox_cart"));
    public static final DeferredItem<OxCart.CartItem> OX_CART_ITEM = TRTRItems.ITEMS.registerItem("ox_cart", OxCart.CartItem::new,
            new Item.Properties().stacksTo(1));

    // —— 蒸汽机车 ——
    public static final DeferredHolder<EntityType<?>, EntityType<SteamLocomotive>> STEAM_LOCOMOTIVE = ENTITIES.register("steam_locomotive",
            () -> EntityType.Builder.<SteamLocomotive>of(SteamLocomotive::new, MobCategory.MISC).sized(0.98F, 1.2F).clientTrackingRange(10)
                    .build("steam_locomotive"));
    public static final DeferredItem<Locomotive.LocomotiveItem> STEAM_LOCOMOTIVE_ITEM = TRTRItems.ITEMS.registerItem("steam_locomotive",
            properties -> new Locomotive.LocomotiveItem(properties, SteamLocomotive::onRail), new Item.Properties().stacksTo(1));

    private static final java.util.Set<String> HINTS = java.util.Set.of("back_basket", "ox_cart", "steam_locomotive");

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class, event -> event.enqueueWork(com.trtr.component.ItemWeights::register));
        modBus.addListener(HaulagePayloads::register);
        // hoppers and every other machine that asks for the vehicle's inventory
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerEntity(Capabilities.ItemHandler.ENTITY, OX_CART.get(), (cart, context) -> new InvWrapper(cart));
            event.registerEntity(Capabilities.ItemHandler.ENTITY_AUTOMATION, OX_CART.get(), (cart, side) -> new InvWrapper(cart));
            event.registerEntity(Capabilities.ItemHandler.ENTITY_AUTOMATION, STEAM_LOCOMOTIVE.get(), (engine, side) -> engine.hopperSide());
        });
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
