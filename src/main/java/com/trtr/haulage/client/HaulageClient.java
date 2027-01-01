package com.trtr.haulage.client;

import com.trtr.TRTR;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.HaulagePayloads;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 运输一线的客户端：背包的按键、界面和背上的样子，车的渲染。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class HaulageClient {
    public static final KeyMapping OPEN_PACK = new KeyMapping("key.trtr.back_basket", GLFW.GLFW_KEY_B, "key.categories.trtr");

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN_PACK);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OPEN_PACK.consumeClick()) {
            if (minecraft.player != null && minecraft.screen == null) PacketDistributor.sendToServer(new HaulagePayloads.OpenPack());
        }
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(HaulageModule.PACK_MENU.get(), PackScreen::new);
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
