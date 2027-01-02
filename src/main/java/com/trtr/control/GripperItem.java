package com.trtr.control;

import java.util.List;
import java.util.Locale;

import com.trtr.process.Manipulator.Grip;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

/** 机械手末端的夹具：钢爪、吸盘、电磁铁，各抓得住不同的东西。 */
public class GripperItem extends Item {
    private final Grip grip;

    public GripperItem(Properties properties, Grip grip) {
        super(properties.stacksTo(1));
        this.grip = grip;
    }

    @Nullable
    public static Grip of(ItemStack stack) {
        return stack.getItem() instanceof GripperItem gripper ? gripper.grip : null;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.gripper." + grip.key(), String.format(Locale.ROOT, "%.0f", grip.kg)).withStyle(ChatFormatting.GRAY));
    }
}
