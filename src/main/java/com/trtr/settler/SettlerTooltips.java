package com.trtr.settler;

import com.trtr.TRTR;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 仓库旗、柴堆场旗、值班钟和更鼓的用法提示。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class SettlerTooltips {
    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        String key = stack.is(SettlerModule.STORAGE_FLAG_ITEM.get()) ? "storage_flag"
                : stack.is(SettlerModule.HEAP_FLAG_ITEM.get()) ? "heap_flag"
                : stack.is(SettlerModule.WATCHMAN_CLOCK_ITEM.get()) ? "watchman_clock"
                : stack.is(SettlerModule.WATCH_DRUM_ITEM.get()) ? "watch_drum"
                : stack.is(com.trtr.storage.StorageModule.SHELF_ITEM.get()) ? "storage_shelf"
                : stack.is(SettlerModule.INK_STICK.get()) ? "ink_stick" : null;
        if (key != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + key).withStyle(ChatFormatting.GRAY));
        }
    }

    private SettlerTooltips() {}
}
