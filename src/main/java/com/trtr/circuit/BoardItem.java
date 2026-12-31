package com.trtr.circuit;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 一块电路板。空的能叠；装了元件的各是各的。 */
public class BoardItem extends Item {
    private final Board.Kind kind;

    public BoardItem(Properties properties, Board.Kind kind) {
        super(properties);
        this.kind = kind;
    }

    public Board.Kind kind() {
        return kind;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        Board board = stack.get(CircuitModule.BOARD.get());
        return board != null && !board.parts().isEmpty() ? 1 : super.getMaxStackSize(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Board board = stack.get(CircuitModule.BOARD.get());
        if (board == null || board.parts().isEmpty() && board.wires().isEmpty()) return;
        contents(board, lines);
    }

    /** 装着什么，几样写在一起。 */
    static void contents(Board board, List<Component> lines) {
        java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
        java.util.Map<String, Component> names = new java.util.HashMap<>();
        for (Board.Placed placed : board.parts()) {
            String id = placed.stack().getDescriptionId();
            counts.merge(id, 1, Integer::sum);
            names.putIfAbsent(id, placed.stack().getHoverName());
        }
        counts.forEach((id, count) -> lines.add(Component.translatable("tooltip.trtr.circuit_board.part", count, names.get(id)).withStyle(ChatFormatting.DARK_AQUA)));
        lines.add(Component.translatable("tooltip.trtr.circuit_board.wires", board.wires().size(), Parts.si(board.volts(), "V")).withStyle(ChatFormatting.GRAY));
    }
}
