package com.trtr.life;

import com.trtr.TRTR;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class LifeClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LifeModule.THROWN_SPEAR.get(), ThrownItemRenderer::new);
    }

    private LifeClient() {}
}
