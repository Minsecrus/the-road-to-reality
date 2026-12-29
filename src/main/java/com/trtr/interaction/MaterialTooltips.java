package com.trtr.interaction;

import java.util.List;
import java.util.Map;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 成分的呈现（docs/022 信息层次）：平时只给一行成色描述，按住 Shift 列出成分。
 * 仪器系统落地后，数值一层改由仪器解锁。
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
        if (!net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("trtr")) {
            return;
        }
        String hint = HINTS.get(path);
        if (hint == null && TRTRItems.CastShape.ofRawMold(stack) != null) hint = "raw_mold";
        if (hint == null && TRTRItems.CastShape.ofMold(stack) != null) hint = "mold";
        if (hint == null && TRTRItems.CastShape.ofHead(stack) != null) hint = "tool_head";
        if (hint != null) {
            lines.add(Component.translatable("tooltip.trtr." + hint).withStyle(ChatFormatting.GRAY));
        }
        boolean metal = TRTRItems.CastShape.ofMetalItem(stack) != null || stack.is(TRTRItems.CRUDE_COPPER.get());
        if (metal) {
            Mixture mixture = Compositions.of(stack);
            lines.add(Component.translatable("tooltip.trtr.copper." + MaterialProperties.copperAppearance(mixture))
                    .withStyle(ChatFormatting.GOLD));
            if (TRTRItems.CastShape.ofMetalItem(stack) != null) {
                lines.add(Component.translatable("tooltip.trtr.work_hardening", Compositions.workHardening(stack),
                        MaterialProperties.copperWorkLimit(mixture)).withStyle(ChatFormatting.GRAY));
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
        double total = composition.amounts().values().stream().mapToDouble(Double::doubleValue).sum();
        composition.amounts().entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                .forEach(entry -> lines.add(Component.translatable("tooltip.trtr.component",
                        Component.translatable("substance.trtr." + entry.getKey()),
                        String.format(java.util.Locale.ROOT, "%.1f", 100.0 * entry.getValue() / total))
                        .withStyle(ChatFormatting.DARK_AQUA)));
    }

    private MaterialTooltips() {}
}
