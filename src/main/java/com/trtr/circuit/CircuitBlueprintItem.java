package com.trtr.circuit;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 电路图：照一块板子描下来的，元件写着数值，不是真元件。 */
public class CircuitBlueprintItem extends Item {
    public CircuitBlueprintItem(Properties properties) {
        super(properties);
    }

    public static Board design(ItemStack stack) {
        return stack.is(CircuitModule.CIRCUIT_BLUEPRINT.get()) ? stack.get(CircuitModule.BOARD.get()) : null;
    }

    public static ItemStack of(Board board) {
        ItemStack stack = new ItemStack(CircuitModule.CIRCUIT_BLUEPRINT.get());
        stack.set(CircuitModule.BOARD.get(), board);
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Board design = design(stack);
        if (design != null) BoardItem.contents(design, lines);
    }
}
