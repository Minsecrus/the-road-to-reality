package com.trtr.forge;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：钢件与泡钢件用自己的贴图，烧红的工件按火色发光，回过火的带着回火色，火钳画出夹着的工件。 */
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
                ItemProperties.register(tongs, id("holding"), (stack, level, entity, seed) -> ForgeLooks.holding(stack, now()));
            }
            for (Item item : hotItems()) ItemProperties.register(item, id("glow"), (stack, level, entity, seed) -> ForgeLooks.glow(stack, now()));
        });
    }

    /** 这些锻件通体是金属，整张图一起染。烧红的模型第 0 层是灰度的工件，火钳上那件在第 1 层；颜色每帧按当前温度算，凉下去就一路褪回来。 */
    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? ForgeLooks.tint(stack, now()) : -1, hotItems());
        event.register((stack, layer) -> layer == 1 ? ForgeLooks.tint(TongsItem.held(stack), now()) : -1,
                ForgeModule.WOODEN_TONGS.get(), ForgeModule.IRON_TONGS.get());
    }

    private static Item[] hotItems() {
        return TRTRItems.ITEMS.getEntries().stream().map(entry -> (Item) entry.get()).filter(HotItem.class::isInstance).toArray(Item[]::new);
    }

    /** 属性和颜色看同一个钟，不然临界温度上会一帧有模型没颜色。还没进世界时没有热东西可看。 */
    private static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    private static void steel(Item item) {
        ItemProperties.register(item, id("steel"), (stack, level, entity, seed) -> ForgeLooks.steel(stack));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private ForgeClient() {}
}
