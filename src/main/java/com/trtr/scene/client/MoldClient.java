package com.trtr.scene.client;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.scene.MoldModule;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 刻范的界面，和刻了一半的范坯在物品栏里的样子。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class MoldClient {
    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(MoldModule.MENU.get(), MoldScreen::new);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(TRTRItems.MOLD_BLANK.get(), ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "carved"),
                (stack, level, holder, seed) -> stack.has(MoldModule.CARVED_CLAY.get()) ? 1 : 0));
    }

    private MoldClient() {}
}
