package com.trtr.interaction;

import java.util.List;
import java.util.Map;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 成分的呈现（docs/022 信息层次）：平时只给一行成色描述，按住 Shift 列出成分。
 * 成分显示到哪一层（定性、百分数、完整数值）由 com.trtr.knowledge.Descriptor 按仪器决定。
 */
public final class MaterialTooltips {
    private static final Map<String, String> HINTS = Map.ofEntries(
            Map.entry("firewood", "firewood"), Map.entry("firewood_stack", "firewood_stack"),
            Map.entry("tempered_clay", "tempered_clay"), Map.entry("mold_blank", "mold_blank"),
            Map.entry("kiln", "kiln"), Map.entry("crucible_furnace", "crucible_furnace"),
            Map.entry("bellows", "bellows"), Map.entry("stone_hammer", "stone_hammer"),
            Map.entry("sieve", "sieve"), Map.entry("malachite_chunk", "ore_chunk"),
            Map.entry("crushed_ore", "crushed_ore"), Map.entry("ore_concentrate", "ore_concentrate"),
            Map.entry("slag", "slag"), Map.entry("crude_copper", "crude_copper"),
            Map.entry("raw_crucible", "raw_crucible"));

    public static void append(ItemStack stack, List<Component> lines, boolean shift) {
        String path = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        boolean ours = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("trtr");
        if (!ours && !stack.has(TRTRComponents.COMPOSITION.get())) {
            return;
        }
        String hint = HINTS.get(path);
        if (hint == null && TRTRItems.CastShape.ofRawMold(stack) != null) hint = "raw_mold";
        if (hint == null && TRTRItems.CastShape.ofMold(stack) != null) hint = "mold";
        if (hint == null && TRTRItems.CastShape.ofHead(stack) != null) hint = "tool_head";
        if (hint != null) {
            lines.add(Component.translatable("tooltip.trtr." + hint).withStyle(ChatFormatting.GRAY));
        }
        boolean metal = TRTRItems.CastShape.ofMetalItem(stack) != null || stack.is(TRTRItems.CRUDE_COPPER.get()) || stack.is(Items.COPPER_INGOT);
        if (metal) {
            Mixture mixture = Compositions.of(stack);
            lines.add(Component.translatable("tooltip.trtr.copper." + CopperAlloy.appearance(mixture))
                    .withStyle(ChatFormatting.GOLD));
            if (TRTRItems.CastShape.ofMetalItem(stack) != null) {
                lines.add(Component.translatable("tooltip.trtr.work_hardening", Compositions.workHardening(stack),
                        CopperAlloy.workLimit(mixture)).withStyle(ChatFormatting.GRAY));
            }
        }
        Composition composition = stack.get(TRTRComponents.COMPOSITION.get());
        if (composition == null || composition.isEmpty()) {
            return;
        }
        if (!shift) {
            lines.add(Component.translatable("tooltip.trtr.hold_shift").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        // 数值一层由仪器解锁（docs/022）：描述器按正在看提示的玩家手边的仪器决定显示到哪一层。
        com.trtr.knowledge.Descriptor.appendComposition(stack, lines);
    }

    private MaterialTooltips() {}
}
