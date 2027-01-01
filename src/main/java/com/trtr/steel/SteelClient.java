package com.trtr.steel;

import com.trtr.TRTR;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.Castings;
import com.trtr.process.Soundness;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端：锭头的端面上看得见缩管的黑窟窿。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SteelClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ForgeModule.WROUGHT_IRON_BAR.get(), ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "piped"),
                (stack, level, entity, seed) -> Castings.flaw(stack).shrink() >= 10 * Soundness.HEARD ? 1 : 0));
    }

    private SteelClient() {}
}
