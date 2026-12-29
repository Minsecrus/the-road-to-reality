package com.trtr.settler;

import java.util.List;

import com.trtr.process.ChargeSheetRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 配料单（docs/021 职业）。记录见 {@link ChargeSheets}，重放见 {@link SmelterJob}。 */
public class ChargeSheetItem extends Item {
    public ChargeSheetItem(Properties properties) {
        super(properties);
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return stack.has(SettlerModule.SHEET.get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        ChargeSheet sheet = stack.get(SettlerModule.SHEET.get());
        if (sheet == null) {
            lines.add(Component.translatable("tooltip.trtr.charge_sheet.blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        ChargeSheetRules.Summary summary = sheet.summary();
        if (sheet.generic()) {
            // Recorded on some other device: what it uses up, how many operations, how long.
            ResourceLocation device = ResourceLocation.tryParse(sheet.device());
            lines.add(Component.translatable("tooltip.trtr.charge_sheet.device", device == null ? Component.literal(sheet.device())
                    : BuiltInRegistries.BLOCK.get(device).getName()).withStyle(ChatFormatting.GRAY));
            summary.charge().forEach((item, count) -> lines.add(
                    Component.translatable("tooltip.trtr.charge_sheet.charge", itemName(item), count).withStyle(ChatFormatting.GRAY)));
            lines.add(Component.translatable("tooltip.trtr.charge_sheet.steps", sheet.ops().size()).withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.trtr.charge_sheet.time", summary.totalSeconds()).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        summary.charge().forEach((item, count) -> lines.add(
                Component.translatable("tooltip.trtr.charge_sheet.charge", itemName(item), count).withStyle(ChatFormatting.GRAY)));
        summary.fuel().forEach((item, count) -> lines.add(
                Component.translatable("tooltip.trtr.charge_sheet.fuel", itemName(item), count).withStyle(ChatFormatting.GRAY)));
        lines.add(Component.translatable("tooltip.trtr.charge_sheet.blast", summary.blastSeconds(), summary.blowSeconds())
                .withStyle(ChatFormatting.GRAY));
        for (String mold : summary.molds()) {
            lines.add(Component.translatable("tooltip.trtr.charge_sheet.mold",
                    Component.translatable("item.trtr." + mold + "_mold")).withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable("tooltip.trtr.charge_sheet.time", summary.totalSeconds()).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static Component itemName(String id) {
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key == null ? Component.literal(id) : BuiltInRegistries.ITEM.get(key).getDescription();
    }
}
