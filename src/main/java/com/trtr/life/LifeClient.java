package com.trtr.life;

import com.trtr.TRTR;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class LifeClient {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LifeModule.THROWN_SPEAR.get(), ThrownItemRenderer::new);
    }

    /** 食物看得出新不新鲜：放到后来颜色发暗，坏了发绿。 */
    @SubscribeEvent
    public static void tintFood(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> {
            var level = Minecraft.getInstance().level;
            double fresh = level == null ? 1 : Perishables.freshness(stack, level);
            return fresh <= 0 ? ROTTEN : fresh <= TIRED ? OFF_COLOUR : -1;
        }, Perishables.items());
    }

    private static final int ROTTEN = 0xFF93A666;
    private static final int OFF_COLOUR = 0xFFD8D2B8;
    /** 剩下不到这么多日子时开始发暗。 */
    private static final double TIRED = 1 / 3.0;

    private LifeClient() {}
}
