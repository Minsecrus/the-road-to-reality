package com.trtr.bronze;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端：铜族工具头和工具按合金换贴图。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class BronzeClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (TRTRItems.CastShape shape : TRTRItems.CastShape.values()) {
                for (Item item : new Item[] {shape.head(), shape.tool()}) {
                    if (item != null) {
                        ItemProperties.register(item, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "alloy"),
                                (stack, level, entity, seed) -> AlloyLooks.alloy(stack));
                    }
                }
            }
        });
    }

    private BronzeClient() {}
}
