package com.trtr.scene;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.crafting.KnappingMenu;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 打制燧石：打了一半的燧石记着剩下的样子，放下了还能接着打。 */
@Module
@EventBusSubscriber(modid = TRTR.MODID)
public final class KnapModule {
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Knapped>> KNAPPED = TRTRComponents.COMPONENTS.registerComponentType("knapped",
            builder -> builder.persistent(Knapped.CODEC).networkSynchronized(Knapped.STREAM_CODEC));

    public static void init(IEventBus modBus) {}

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        Knapped begun = event.getItemStack().get(KNAPPED.get());
        if (begun == null) return;
        for (KnappingMenu.Shape shape : KnappingMenu.shapes()) {
            if (shape.id().equals(begun.shape())) event.getToolTip().add(Component.translatable("tooltip.trtr.knapped", shape.result().get().getHoverName()).withStyle(ChatFormatting.GRAY));
        }
    }

    private KnapModule() {}
}
