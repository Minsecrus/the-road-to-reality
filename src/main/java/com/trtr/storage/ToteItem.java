package com.trtr.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;

/**
 * 搬在手里、装在车上的周转箱：里面的东西跟着走，重量照算（component.ItemWeights）。一箱只占车上一格，装卸快得多。
 * 没封的箱子，车夫往里装散货，到了地方把货取出来、空箱留在车上再用；封了的整箱交到。
 */
public class ToteItem extends BlockItem {
    public static final int SLOTS = 27;

    public ToteItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** 箱子不能再装进箱子、背篓里。 */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    /** 没贴标签的箱子，谁都能往里装、往外拿。 */
    public static boolean open(ItemStack stack) {
        return stack.getItem() instanceof ToteItem && !stack.has(StorageModule.TOTE_LABEL.get());
    }

    public static boolean empty(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().findAny().isEmpty();
    }

    /** 把里面的每一叠换成 change 给的那一叠。 */
    public static void rewrite(ItemStack box, UnaryOperator<ItemStack> change) {
        NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        items.replaceAll(change);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    /** 往箱子里装，返回装不下的。 */
    public static ItemStack insert(ItemStack box, ItemStack stack, boolean simulate) {
        ItemStack rest = stack.copy();
        if (rest.isEmpty() || !rest.canFitInsideContainerItems()) return rest;
        List<ItemStack> items = new ArrayList<>(NonNullList.withSize(SLOTS, ItemStack.EMPTY));
        List<ItemStack> held = box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).stream().toList();
        for (int slot = 0; slot < held.size() && slot < SLOTS; slot++) items.set(slot, held.get(slot));
        for (boolean fresh : new boolean[] {false, true}) { // top up what is there before opening a new slot
            for (int slot = 0; slot < SLOTS && !rest.isEmpty(); slot++) {
                ItemStack there = items.get(slot);
                if (there.isEmpty() != fresh || !fresh && !ItemStack.isSameItemSameComponents(there, rest)) continue;
                int moved = Math.min(rest.getCount(), rest.getMaxStackSize() - there.getCount());
                if (moved <= 0) continue;
                items.set(slot, rest.copyWithCount(there.getCount() + moved));
                rest.shrink(moved);
            }
        }
        if (!simulate && rest.getCount() != stack.getCount()) box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return rest;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        ToteLabel label = stack.get(StorageModule.TOTE_LABEL.get());
        if (label != null) lines.add(label.text().copy().withStyle(ChatFormatting.GOLD));
        List<ItemStack> inside = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyStream().toList();
        if (inside.isEmpty()) lines.add(Component.translatable("tooltip.trtr.tote").withStyle(ChatFormatting.GRAY));
        for (ItemStack each : inside.stream().limit(5).toList()) {
            lines.add(Component.translatable("tooltip.trtr.tote.line", each.getHoverName(), each.getCount()).withStyle(ChatFormatting.GRAY));
        }
        if (inside.size() > 5) lines.add(Component.translatable("tooltip.trtr.tote.more", inside.size() - 5).withStyle(ChatFormatting.GRAY));
    }
}
