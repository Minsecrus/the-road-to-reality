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

/**
 * 一只背包里面的实时视图。{@link #of} 给出玩家背着的那只，同一只背包总是同一个对象，几处同时用也只有一份账。
 * 每次改动立刻写回背包物品。就地改了取出来的物品（耐久、数量），要调 {@link #setChanged()}，和原版容器一样。
 *
 * <p>背包被换下、收走以后，这个视图的容量变成 0：读到的都是空，写入一概不理。所以摆格子要用 {@link PackSlot}，
 * 它会先问 {@link #canPlaceItem}；原版的 {@code Slot} 什么都收，放进失效的视图里就没了。
 *
 * <p>客户端的视图只是镜像，服务端重发背包时会换成新的物品对象，它跟着换，不失效。
 */
public final class PackContainer implements Container {
    private static final NonNullList<ItemStack> NOTHING = NonNullList.create();
    private static final PackContainer NONE = new PackContainer(() -> ItemStack.EMPTY, ItemStack.EMPTY, false);

    private final Supplier<ItemStack> place;
    private final boolean mirror;
    private ItemStack pack;
    private ItemContainerContents read;
    private NonNullList<ItemStack> items = NOTHING;
    /** 写回那一刻每格的样子，用来看出有没有就地改动。 */
    private List<ItemStack> written = List.of();

    private PackContainer(Supplier<ItemStack> place, ItemStack pack, boolean mirror) {
        this.place = place;
        this.pack = pack;
        this.mirror = mirror;
    }

    /** 玩家背着的那只背包里面；没背着时容量为 0。 */
    public static PackContainer of(Player player) {
        ItemStack worn = WornPack.get(player);
        if (worn.isEmpty()) return NONE;
        WornPack.Views views = player.getData(WornPack.VIEWS);
        if (views.worn == null || views.worn.pack().isEmpty()) {
            views.worn = new PackContainer(() -> WornPack.get(player), worn, player.level().isClientSide());
        }
        return views.worn;
    }

    /** 没背着、揣在物品栏或拿在手里的一只；离开物品栏就失效。同样每只只有一份。 */
    static PackContainer spare(Player player, ItemStack pack) {
        List<PackContainer> spares = player.getData(WornPack.VIEWS).spares;
        spares.removeIf(view -> view.pack().isEmpty());
        for (PackContainer view : spares) if (view.pack == pack) return view;
        PackContainer made = new PackContainer(() -> has(player, pack) ? pack : ItemStack.EMPTY, pack, false);
        spares.add(made);
        return made;
    }

    private static boolean has(Player player, ItemStack pack) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) if (player.getInventory().getItem(slot) == pack) return true;
        return false;
    }

    private ItemStack pack() {
        ItemStack now = place.get();
        if (mirror) pack = now;
        return now == pack ? pack : ItemStack.EMPTY;
    }

    private NonNullList<ItemStack> items() {
        ItemStack now = pack();
        if (!(now.getItem() instanceof PackItem kind)) return NOTHING;
        ItemContainerContents inside = now.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != read) {
            read = inside;
            // a pack that once held more than its kind does now still shows everything
            items = NonNullList.withSize(Math.max(kind.slots(), inside.getSlots()), ItemStack.EMPTY);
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
        NonNullList<ItemStack> now = items();
        boolean same = true;
        for (int slot = 0; slot < now.size() && same; slot++) same = ItemStack.matches(now.get(slot), written.get(slot));
        if (same) return;
        written = copies();
        read = ItemContainerContents.fromItems(now);
        pack().set(DataComponents.CONTAINER, read);
    }

    @Override
    public int getContainerSize() {
        return items().size();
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

    /** 背包、潜影盒这类自己能装东西的不收，免得一层套一层。 */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot >= 0 && slot < getContainerSize() && stack.canFitInsideContainerItems();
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

    /** 整份都放得下。 */
    public boolean fits(ItemStack stack) {
        int left = stack.getCount();
        for (ItemStack there : items()) {
            if (there.isEmpty()) left -= getMaxStackSize(stack);
            else if (ItemStack.isSameItemSameComponents(there, stack)) left -= getMaxStackSize(there) - there.getCount();
        }
        return left <= 0 && stack.canFitInsideContainerItems();
    }

    /** 往里收：先补同类的堆，{@code newSlots} 时再占空格。从 {@code stack} 里扣掉收下的，返回收了几件。 */
    public int take(ItemStack stack, boolean newSlots) {
        int before = stack.getCount();
        NonNullList<ItemStack> now = items();
        if (stack.isEmpty() || now.isEmpty() || !stack.canFitInsideContainerItems()) return 0;
        for (int slot = 0; slot < now.size() && stack.isStackable() && !stack.isEmpty(); slot++) {
            ItemStack there = now.get(slot);
            if (!ItemStack.isSameItemSameComponents(there, stack)) continue;
            int moved = Math.min(stack.getCount(), getMaxStackSize(there) - there.getCount());
            if (moved <= 0) continue;
            there.grow(moved);
            there.setPopTime(5);
            stack.shrink(moved);
        }
        for (int slot = 0; slot < now.size() && newSlots && !stack.isEmpty(); slot++) {
            if (!now.get(slot).isEmpty()) continue;
            now.set(slot, stack.split(getMaxStackSize(stack)));
            now.get(slot).setPopTime(5);
        }
        if (stack.getCount() != before) setChanged();
        return before - stack.getCount();
    }
}
