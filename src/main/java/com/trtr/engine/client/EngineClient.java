package com.trtr.engine.client;

import com.trtr.TRTR;
import com.trtr.engine.EngineModule;
import com.trtr.engine.EnginePayloads;
import com.trtr.engine.Tractor;
import com.trtr.haulage.client.LocomotiveRenderer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** 车的客户端：农具的按键，车的渲染。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class EngineClient {
    public static final KeyMapping IMPLEMENT = new KeyMapping("key.trtr.implement", GLFW.GLFW_KEY_G, "key.categories.trtr");

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(IMPLEMENT);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (IMPLEMENT.consumeClick()) {
            if (minecraft.player != null && minecraft.player.getVehicle() instanceof Tractor) PacketDistributor.sendToServer(new EnginePayloads.Implement());
        }
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (var part : VehicleRenderer.PARTS) event.register(part);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(EngineModule.LORRY.get(), VehicleRenderer.LorryRenderer::new);
        event.registerEntityRenderer(EngineModule.TRACTOR.get(), VehicleRenderer.TractorRenderer::new);
        event.registerEntityRenderer(EngineModule.MOTOR_LOCOMOTIVE.get(), context -> new LocomotiveRenderer(context, VehicleRenderer.LOCOMOTIVE));
    }

    private EngineClient() {}
}
