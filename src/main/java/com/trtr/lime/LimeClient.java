package com.trtr.lime;

import com.trtr.TRTR;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端：釉色、玻璃颜色和吹管上的玻璃料。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class LimeClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item crock : new Item[] {LimeModule.RAW_CROCK.get(), LimeModule.CROCK.get()}) {
                ItemProperties.register(crock, id("glaze"), (stack, level, entity, seed) -> WareLooks.glaze(stack));
            }
            for (Item ware : new Item[] {LimeModule.GLASS_FLASK.get(), LimeModule.GLASS_RETORT.get(), LimeModule.GLASS_TUBE.get(),
                    LimeModule.GLASS_LENS.get(), LimeModule.LAMP_CHIMNEY.get(), LimeModule.GLASS_CYLINDER.get()}) {
                ItemProperties.register(ware, id("glass_color"), (stack, level, entity, seed) -> WareLooks.glassColor(stack));
            }
            ItemProperties.register(LimeModule.BLOWPIPE.get(), id("gather"), (stack, level, entity, seed) -> WareLooks.gather(stack));
        });
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private LimeClient() {}
}
