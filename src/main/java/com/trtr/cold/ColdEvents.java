package com.trtr.cold;

import java.util.Set;

import com.trtr.TRTR;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 制冷模块的物品提示：这几件东西单看模样看不出该怎么接，提示里说一句。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ColdEvents {
    private static final Set<String> HINTS = Set.of("ammonia_compressor", "refrigerant_condenser", "expansion_valve",
            "evaporator_coil", "refrigerant_line", "refrigerator", "ice_plant", "insulating_panel");

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        var id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
    }

    private ColdEvents() {}
}
