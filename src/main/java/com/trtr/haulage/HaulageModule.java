package com.trtr.haulage;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 运输（docs/018 固体物流）：背包、牛车、蒸汽机车。
 * 车是实体（本包），模型是方块模型（assets/trtr/models/block/haulage_*），由 client 子包画出来。
 */
@Module
public final class HaulageModule {
    // —— 随身收纳（docs/053）——
    public static final DeferredItem<PackItem> GRASS_SATCHEL = pack("grass_satchel", 27);
    public static final DeferredItem<PackItem> BACK_BASKET = pack("back_basket", 81);
    public static final DeferredItem<PackItem> LEATHER_PACK = pack("leather_pack", 108);
    public static final DeferredItem<PackItem> CANVAS_PACK = pack("canvas_pack", 144);
    public static final DeferredItem<PackItem> FRAME_PACK = pack("frame_pack", 180);
    /** 工具袋里当前露在口上的格号（0～8）。 */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Integer>> TOOL_POUCH_ACTIVE =
            com.trtr.TRTRComponents.COMPONENTS.registerComponentType("tool_pouch_active",
                    builder -> builder.persistent(com.mojang.serialization.Codec.intRange(0, ToolPouchItem.SLOTS - 1))
                            .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));
    public static final DeferredItem<ToolPouchItem> TOOL_POUCH = TRTRItems.ITEMS.registerItem("tool_pouch", ToolPouchItem::new,
            new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    /** 常见树上折的嫩枝，和柳条一样编筐。 */
    public static final DeferredItem<Item> PLIANT_TWIG = TRTRItems.ITEMS.registerItem("pliant_twig", Item::new);
    public static final DeferredHolder<MenuType<?>, MenuType<PackMenu>> PACK_MENU =
            TRTRMenus.MENUS.register("pack", () -> IMenuTypeExtension.create(PackMenu::read));
    public static final DeferredHolder<MenuType<?>, MenuType<ToolPouchMenu>> TOOL_POUCH_MENU =
            TRTRMenus.MENUS.register("tool_pouch", () -> IMenuTypeExtension.create(ToolPouchMenu::read));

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
    /** 机车上装的是哪只弹簧。 */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<net.minecraft.world.item.component.ItemContainerContents>> SPRING =
            com.trtr.TRTRComponents.COMPONENTS.registerComponentType("spring", builder -> builder.persistent(net.minecraft.world.item.component.ItemContainerContents.CODEC)
                    .networkSynchronized(net.minecraft.world.item.component.ItemContainerContents.STREAM_CODEC));
    public static final DeferredItem<Locomotive.LocomotiveItem> STEAM_LOCOMOTIVE_ITEM = TRTRItems.ITEMS.registerItem("steam_locomotive",
            properties -> new Locomotive.LocomotiveItem(properties, SteamLocomotive::onRail), new Item.Properties().stacksTo(1));

    // —— 铁路 ——
    /** 路签架：单线区间两头各一座。 */
    public static final net.neoforged.neoforge.registries.DeferredBlock<TokenPostBlock> TOKEN_POST = com.trtr.TRTRBlocks.BLOCKS.register("token_post",
            () -> new TokenPostBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(1.5F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion().randomTicks()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> TOKEN_POST_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TOKEN_POST);
    /** 闸具：装在矿车上。 */
    public static final DeferredItem<Brakes.Gear> BRAKE_GEAR = TRTRItems.ITEMS.registerItem("brake_gear", Brakes.Gear::new, new Item.Properties().durability(1000));

    private static final java.util.Set<String> HINTS = java.util.Set.of("ox_cart", "steam_locomotive");

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class, event -> event.enqueueWork(com.trtr.component.ItemWeights::register));
        WornPack.ATTACHMENTS.register(modBus);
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

    private static DeferredItem<PackItem> pack(String name, int slots) {
        return TRTRItems.ITEMS.registerItem(name, properties -> new PackItem(properties, slots),
                new Item.Properties().stacksTo(1).component(DataComponents.CONTAINER, ItemContainerContents.EMPTY));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private HaulageModule() {}
}
