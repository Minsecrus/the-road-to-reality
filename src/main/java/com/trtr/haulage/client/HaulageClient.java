package com.trtr.haulage.client;

import com.trtr.TRTR;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.HaulagePayloads;
import com.trtr.haulage.ToolPouchItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 运输一线的客户端：背包与工具袋的按键、滚轮切换、界面和背上的样子，车的渲染。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class HaulageClient {
    public static final KeyMapping OPEN_PACK = new KeyMapping("key.trtr.back_basket", GLFW.GLFW_KEY_B, "key.categories.trtr");
    public static final KeyMapping CYCLE_TOOL_POUCH = new KeyMapping("key.trtr.tool_pouch_cycle", GLFW.GLFW_KEY_V, "key.categories.trtr");

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PACK);
        event.register(CYCLE_TOOL_POUCH);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(HaulageModule.TOOL_POUCH.get(),
                ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "pouch_tool"),
                (stack, level, entity, seed) -> ToolPouchItem.handleModel(stack)));
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN_PACK.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) PacketDistributor.sendToServer(new HaulagePayloads.OpenPack());
        }
        while (CYCLE_TOOL_POUCH.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) {
                int delta = minecraft.player.isShiftKeyDown() ? -1 : 1;
                PacketDistributor.sendToServer(new HaulagePayloads.CycleToolPouch(delta));
            }
        }
    }

    /** Shift + 滚轮：手里拿着工具袋，或者拿着工具且身上带着装着工具的工具袋时，直接切袋中工具而不换快捷栏格。 */
    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen != null || minecraft.player == null || !minecraft.player.isShiftKeyDown()) return;
        double delta = event.getScrollDeltaY();
        if (delta == 0) return;
        ItemStack main = minecraft.player.getMainHandItem();
        boolean switchable = main.getItem() instanceof ToolPouchItem
                || (ToolPouchItem.accepts(main) && ToolPouchItem.hasLoadedPouch(minecraft.player));
        if (!switchable) return;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new HaulagePayloads.CycleToolPouch(delta > 0 ? -1 : 1));
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(HaulageModule.PACK_MENU.get(), PackScreen::new);
        event.register(HaulageModule.TOOL_POUCH_MENU.get(), ToolPouchScreen::new);
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (var part : BlockModels.ALL) event.register(part);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HaulageModule.OX_CART.get(), OxCartRenderer::new);
        event.registerEntityRenderer(HaulageModule.STEAM_LOCOMOTIVE.get(), context -> new LocomotiveRenderer(context, BlockModels.STEAM_LOCOMOTIVE));
    }

    @SubscribeEvent
    public static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (PlayerSkin.Model skin : event.getSkins()) {
            if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new PackLayer(renderer, event.getContext().getItemRenderer()));
            }
        }
    }

    private HaulageClient() {}
}
