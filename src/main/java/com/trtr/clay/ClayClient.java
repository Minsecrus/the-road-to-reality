package com.trtr.clay;

import com.trtr.TRTR;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：试片上的裂纹、气孔和颜色。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ClayClient {
    private static boolean wet(ItemStack stack) {
        var level = Minecraft.getInstance().level;
        return stack.has(ClayModule.DRYING.get()) && (level == null || Clays.wetness(stack, level.getGameTime()) > 0);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        ResourceLocation look = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "tile");
        event.enqueueWork(() -> {
            // cracks open as the tile dries, and cannot be seen before; pores show only once it is fired
            ItemProperties.register(ClayModule.RAW_TEST_TILE.get(), look, (stack, level, entity, seed) -> wet(stack) ? 0 : TestTileItem.cracks(stack) * 3 / 100F);
            ItemProperties.register(ClayModule.TEST_TILE.get(), look, (stack, level, entity, seed) -> TestTileItem.look(stack));
            ItemProperties.register(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR), ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "glaze"),
                    (stack, level, entity, seed) -> 0.5F * Glazing.fit(stack).ordinal());
            ResourceLocation filled = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "mold_filled");
            ItemProperties.register(ClayModule.BRICK_MOLD.get(), filled, (stack, level, entity, seed) -> BrickMoldItem.isFilled(stack) ? 1.0F : 0.0F);
            ItemProperties.register(ClayModule.LARGE_BRICK_MOLD.get(), filled, (stack, level, entity, seed) -> BrickMoldItem.isFilled(stack) ? 1.0F : 0.0F);
        });
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? 0xFF000000 | TestTileItem.color(stack, false, wet(stack)) : -1, ClayModule.RAW_TEST_TILE.get());
        event.register((stack, layer) -> layer == 0 ? 0xFF000000 | TestTileItem.color(stack, true, false) : layer == 2 ? TestTileItem.glazeColor(stack) : -1, ClayModule.TEST_TILE.get());
    }

    private ClayClient() {}
}
