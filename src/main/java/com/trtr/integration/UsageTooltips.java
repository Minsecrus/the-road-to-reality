package com.trtr.integration;

import java.util.List;
import java.util.regex.Pattern;

import com.trtr.TRTR;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 一行用法说明：物品 trtr:&lt;id&gt; 的译文里有 tooltip.trtr.&lt;id&gt;，而前面的监听都没有显示它，就在最后补上。
 * 各模块原有的提示清单照旧；这里只接住清单里漏掉的和后来只在生成脚本里写了说明的物品，同一行不会出现两次
 * （模块已经显示了这条或它的变体 tooltip.trtr.&lt;id&gt;.* 就不补）。
 * 带参数（%s）的说明要由模块自己填，不在这里显示。只显示，不改任何行为。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class UsageTooltips {
    private static final String PREFIX = "tooltip.trtr.";
    private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?s");

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tooltips(ItemTooltipEvent event) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) {
            return;
        }
        String key = PREFIX + id.getPath();
        Language language = Language.getInstance();
        if (!language.has(key) || ARGUMENT.matcher(language.getOrDefault(key)).find()) {
            return;
        }
        List<Component> lines = event.getToolTip();
        for (Component line : lines) {
            // the line itself, or one of its own variants (tooltip.trtr.work_tag.bound) that the module chose instead
            if (line.getContents() instanceof TranslatableContents contents
                    && (contents.getKey().equals(key) || contents.getKey().startsWith(key + "."))) {
                return;
            }
        }
        lines.add(Math.min(1, lines.size()), Component.translatable(key).withStyle(ChatFormatting.GRAY));
    }

    private UsageTooltips() {}
}
