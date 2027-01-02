package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;

import com.trtr.forge.HotItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.CompoundContainer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 玩家随身的全部格子。自动取料、找工具、认仪器都遍历它，不要直接遍历 {@code player.getInventory()}，那样漏掉背包。
 * 前面是物品栏（含盔甲和副手），然后是背着的背包，最后是揣在物品栏里、装着东西的背包，所以用料先用身上散放的。
 * 背包本身和里面的东西各算各的，每样只出现一次。以后的工具袋、样品袋也接在这里，用它的地方不用改。
 * 就地改了取出来的物品，改完调 {@code setChanged()}。
 */
public final class Carried {
    public static Container of(Player player) {
        Container all = player.getInventory();
        for (PackContainer pack : packs(player)) all = new CompoundContainer(all, pack);
        for (ToolPouchContainer pouch : pouches(player)) all = new CompoundContainer(all, pouch);
        return all;
    }

    /** 随身的工具袋（物品栏里、背着的背包里的都算），只算装着东西的。 */
    static List<ToolPouchContainer> pouches(Player player) {
        List<ToolPouchContainer> list = new ArrayList<>();
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getContainerSize(); slot++) {
            int idx = slot;
            ItemStack stack = inv.getItem(idx);
            if (stack.getItem() instanceof ToolPouchItem
                    && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).getSlots() > 0) {
                list.add(ToolPouchContainer.of(stack, () -> inv.getItem(idx), null));
            }
        }
        PackContainer worn = PackContainer.of(player);
        for (int slot = 0; slot < worn.getContainerSize(); slot++) {
            int idx = slot;
            ItemStack stack = worn.getItem(idx);
            if (stack.getItem() instanceof ToolPouchItem
                    && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).getSlots() > 0) {
                list.add(ToolPouchContainer.of(stack, () -> worn.getItem(idx), worn::setChanged));
            }
        }
        return list;
    }

    /** 随身的背包：背着的在前，揣着的只算装了东西的。 */
    static List<PackContainer> packs(Player player) {
        List<PackContainer> packs = new ArrayList<>();
        if (!WornPack.get(player).isEmpty()) packs.add(PackContainer.of(player));
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.getItem() instanceof PackItem && stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).getSlots() > 0) {
                packs.add(PackContainer.spare(player, stack));
            }
        }
        return packs;
    }

    /** 收进随身：先补同类的堆（物品栏、背包），再占物品栏的空格，满了才占背包的。收不下的留在 {@code stack} 里。 */
    public static void stow(Player player, ItemStack stack) {
        Inventory inventory = player.getInventory();
        PackContainer pack = PackContainer.of(player);
        for (int slot; stack.isStackable() && !stack.isEmpty() && (slot = inventory.getSlotWithRemainingSpace(stack)) >= 0;) {
            ItemStack there = inventory.getItem(slot);
            int moved = Math.min(stack.getCount(), inventory.getMaxStackSize(there) - there.getCount());
            there.grow(moved);
            there.setPopTime(5);
            stack.shrink(moved);
        }
        pack.take(stack, false);
        if (!stack.isEmpty() && inventory.getFreeSlot() >= 0) inventory.add(stack);
        pack.take(stack, true);
    }

    /**
     * 交给玩家，收不下的掉在脚边。人死了或者断了线，随身已经掉完、存好了，再放进去就没了：也掉在脚边。
     * 烫手的手里有空火钳就夹走一件，其余搁在地上凉着（{@link HotItems}）。
     */
    public static void give(Player player, ItemStack stack) {
        boolean gone = !player.isAlive() || player instanceof ServerPlayer server && server.hasDisconnected();
        HotItems.settle(stack, player.level().getGameTime());
        boolean scalds = !gone && HotItems.scalds(player, stack);
        if (scalds) HotItems.grip(player, stack);
        else if (!gone) stow(player, stack);
        if (!stack.isEmpty() && (gone || !player.hasInfiniteMaterials())) player.drop(stack, false);
    }

    /** 刚凉透、刚晾干的这一格并进身上同样的一摞；正拿在手里的、背包里的不动。slot 是 {@link #of} 里的格号，前面的就是物品栏。 */
    public static void regroup(Player player, int slot) {
        Inventory inventory = player.getInventory();
        if (slot == inventory.selected || slot >= inventory.items.size()) return;
        ItemStack stack = inventory.getItem(slot);
        for (int other = 0; other < inventory.items.size() && !stack.isEmpty(); other++) {
            ItemStack pile = inventory.getItem(other);
            if (other == slot || !ItemStack.isSameItemSameComponents(pile, stack)) continue;
            int moved = Math.min(stack.getCount(), pile.getMaxStackSize() - pile.getCount());
            pile.grow(moved);
            stack.shrink(moved);
        }
    }

    private Carried() {}
}
