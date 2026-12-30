package com.trtr.ordnance;

import com.trtr.TRTR;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** 客户端：飞着的铁弹画成它的物品。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class OrdnanceClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(OrdnanceModule.BALL_ENTITY.get(), ThrownItemRenderer::new);
    }

    private OrdnanceClient() {}
}
