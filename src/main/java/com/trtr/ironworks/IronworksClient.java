package com.trtr.ironworks;

import com.trtr.TRTR;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端：木模和砂型画出要铸的东西。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class IronworksClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : new Item[] {IronworksModule.WOODEN_PATTERN.get(), IronworksModule.SAND_MOLD.get()}) {
                ItemProperties.register(item, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "casting"),
                        (stack, level, entity, seed) -> CastLooks.casting(stack));
            }
        });
    }

    private IronworksClient() {}
}
