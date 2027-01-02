package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.jetbrains.annotations.Nullable;

/**
 * 一只工具袋里面的实时视图（docs/053）：每次改动立刻写回工具袋物品；若工具袋本身在背包里，
 * 一并通知背包写回，所以木工台等设备通过 {@link Carried} 扣除袋中工具耐久时不会丢账。
 */
public final class ToolPouchContainer implements Container {
    private final Supplier<ItemStack> place;
    @Nullable
    private final Runnable onSave;
    private ItemStack pouch;
    private ItemContainerContents read;
    private NonNullList<ItemStack> items = NonNullList.withSize(ToolPouchItem.SLOTS, ItemStack.EMPTY);
    private List<ItemStack> written = List.of();

    public ToolPouchContainer(Supplier<ItemStack> place, ItemStack pouch, @Nullable Runnable onSave) {
        this.place = place;
        this.pouch = pouch;
        this.onSave = onSave;
    }

    /** 玩家随身一只工具袋的视图（在物品栏或背着的背包里）。 */
    public static ToolPouchContainer of(ItemStack pouch, Supplier<ItemStack> place, @Nullable Runnable onSave) {
        return new ToolPouchContainer(place, pouch, onSave);
    }

    private ItemStack pouch() {
        ItemStack now = place.get();
        return now == pouch && now.getItem() instanceof ToolPouchItem ? now : ItemStack.EMPTY;
    }

    private NonNullList<ItemStack> items() {
        ItemStack now = pouch();
        if (now.isEmpty()) return NonNullList.create();
        ItemContainerContents inside = now.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != read) {
            read = inside;
            items = NonNullList.withSize(ToolPouchItem.SLOTS, ItemStack.EMPTY);
            inside.copyInto(items);
            written = copies();
        }
        return items;
    }

    private List<ItemStack> copies() {
        List<ItemStack> copies = new ArrayList<>(items.size());
        for (ItemStack stack : items) copies.add(stack.copy());
        return copies;
    }

    @Override
    public void setChanged() {
        ItemStack nowPouch = pouch();
        if (nowPouch.isEmpty()) return;
        NonNullList<ItemStack> now = items();
        boolean same = now.size() == written.size();
        for (int slot = 0; slot < now.size() && same; slot++) {
            same = ItemStack.matches(now.get(slot), written.get(slot));
        }
        if (same) return;
        written = copies();
        read = ItemContainerContents.fromItems(now);
        nowPouch.set(DataComponents.CONTAINER, read);
        ToolPouchItem.clampActive(nowPouch, now);
        if (onSave != null) onSave.run();
    }

    @Override
    public int getContainerSize() {
        return pouch().isEmpty() ? 0 : ToolPouchItem.SLOTS;
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items()) if (!stack.isEmpty()) return false;
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        NonNullList<ItemStack> now = items();
        return slot >= 0 && slot < now.size() ? now.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        ItemStack taken = ContainerHelper.removeItem(items(), slot, count);
        if (!taken.isEmpty()) setChanged();
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return removeItem(slot, Integer.MAX_VALUE);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        NonNullList<ItemStack> now = items();
        if (slot < 0 || slot >= now.size()) return;
        now.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        setChanged();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < getContainerSize() && ToolPouchItem.accepts(stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return getContainerSize() > 0;
    }

    @Override
    public void clearContent() {
        items().replaceAll(stack -> ItemStack.EMPTY);
        setChanged();
    }
}
