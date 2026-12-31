package com.trtr.control;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 程序卡：一块插在可编程控制器里的只读存储板，步序表就记在它上面。拔下来带走，在合成格里照着抄一张，
 * 一条产线调好了就能照搬到下一条。1970 年代的可编程控制器正是这样换程序的——那时候叫"程序盒"。
 */
public class ProgramCardItem extends Item {
    public ProgramCardItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public Component getName(ItemStack stack) {
        Program program = Program.of(stack);
        return program.isEmpty() ? super.getName(stack)
                : Component.translatable("item.trtr.program_card.written", program.steps().size());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Program program = Program.of(stack);
        if (program.isEmpty()) {
            lines.add(Component.translatable("tooltip.trtr.program_card").withStyle(ChatFormatting.GRAY));
            return;
        }
        for (int k = 0; k < program.steps().size(); k++) {
            lines.add(Component.translatable("message.trtr.control.step_line", k + 1,
                    ControlModule.describe(program.steps().get(k), null)).withStyle(ChatFormatting.GRAY));
        }
    }

    /** 一张空卡抄成另一张：两张卡都在合成格里，抄完原卡还在。 */
    public static boolean blank(ItemStack stack) {
        return stack.getItem() instanceof ProgramCardItem && Program.of(stack).isEmpty();
    }

    public static boolean written(ItemStack stack) {
        return stack.getItem() instanceof ProgramCardItem && !Program.of(stack).isEmpty();
    }

    /** 右键空中：把卡上的程序念一遍，不用插进机器。 */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            Program program = Program.of(held);
            player.displayClientMessage(program.isEmpty() ? Component.translatable("message.trtr.control.empty_card")
                    : Component.translatable("message.trtr.control.card_steps", program.steps().size()), true);
        }
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }
}
