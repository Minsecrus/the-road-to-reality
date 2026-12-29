package com.trtr.forge;

import com.trtr.TRTR;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** 客户端：钢件与泡钢件用自己的贴图，火钳画出夹着的工件。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ForgeClient {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (Item item : new Item[] {ForgeModule.WROUGHT_IRON_BAR.get(), ForgeModule.IRON_PLATE.get(),
                    ForgeModule.IRON_PIPE.get(), ForgeModule.IRON_NAILS.get(), ForgeModule.IRON_CHAIN.get()}) {
                steel(item);
            }
            for (ToolKind kind : ToolKind.values()) {
                steel(kind.head());
                steel(kind.tool());
            }
            for (Item tongs : new Item[] {ForgeModule.WOODEN_TONGS.get(), ForgeModule.IRON_TONGS.get()}) {
                ItemProperties.register(tongs, id("holding"), (stack, level, entity, seed) -> ForgeLooks.holding(stack,
                        level != null ? level.getGameTime() : entity != null ? entity.level().getGameTime() : 0));
            }
        });
    }

    private static void steel(Item item) {
        ItemProperties.register(item, id("steel"), (stack, level, entity, seed) -> ForgeLooks.steel(stack));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private ForgeClient() {}
}
