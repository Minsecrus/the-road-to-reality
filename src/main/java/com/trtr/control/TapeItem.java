package com.trtr.control;

import java.util.List;

import com.trtr.process.Numeric;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 穿孔纸带：一寸宽，八行孔，写着一台数控机床要做的活。拿一张纸在数控柜上就打得出来；和一张纸摆在一起照着打一条新的。 */
public class TapeItem extends Item {
    public TapeItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Tape tape = Tape.of(stack);
        if (tape.isEmpty()) lines.add(Component.translatable("tooltip.trtr.punched_tape").withStyle(ChatFormatting.GRAY));
        for (Tape.Line line : tape.lines()) lines.add(Component.translatable("message.trtr.numeric.line", line.part().getDescription(), line.count()).withStyle(ChatFormatting.GRAY));
        if (tape.passes() > Numeric.TAPE_LIFE / 2) {
            lines.add(Component.translatable(tape.passes() > Numeric.TAPE_LIFE * 0.8 ? "tooltip.trtr.punched_tape.ragged" : "tooltip.trtr.punched_tape.soft").withStyle(ChatFormatting.GOLD));
        }
    }
}
