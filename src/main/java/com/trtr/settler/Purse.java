package com.trtr.settler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** 一只钱袋：里面是真的铸币，一枚是一枚，带着自己的成色。币从一只手到另一只手，只会换地方。 */
public final class Purse {
    private final List<ItemStack> coins = new ArrayList<>();

    /** 里面的币一共值多少。 */
    public double value(int civ) {
        double value = 0;
        for (ItemStack stack : coins) value += Coins.value(stack, civ) * stack.getCount();
        return value;
    }

    public int count() {
        return coins.stream().mapToInt(ItemStack::getCount).sum();
    }

    /** 收下这些币。 */
    public void put(ItemStack stack) {
        ItemStack rest = stack.copy();
        for (ItemStack held : coins) {
            if (rest.isEmpty()) return;
            if (!ItemStack.isSameItemSameComponents(held, rest)) continue;
            int moved = Math.min(rest.getCount(), held.getMaxStackSize() - held.getCount());
            held.grow(moved);
            rest.shrink(moved);
        }
        while (!rest.isEmpty()) coins.add(rest.split(rest.getMaxStackSize()));
    }

    /** 取出一枚值不超过 most 的，越值钱的越先；没有返回空。 */
    public ItemStack draw(double most, int civ) {
        ItemStack best = coins.stream().filter(stack -> Coins.value(stack, civ) > 0 && Coins.value(stack, civ) <= most + 1e-9)
                .max(Comparator.comparingDouble(stack -> Coins.value(stack, civ))).orElse(ItemStack.EMPTY);
        if (best.isEmpty()) return ItemStack.EMPTY;
        ItemStack coin = best.split(1);
        coins.removeIf(ItemStack::isEmpty);
        return coin;
    }

    /** 取出 count 枚和 sample 一样的。返回取了几枚。 */
    int draw(ItemStack sample, int count) {
        int drawn = 0;
        for (ItemStack stack : coins) {
            if (drawn < count && ItemStack.isSameItemSameComponents(stack, sample)) drawn += stack.split(count - drawn).getCount();
        }
        coins.removeIf(ItemStack::isEmpty);
        return drawn;
    }

    /** 里面有哪些币，抄一份。 */
    public List<ItemStack> coins() {
        return coins.stream().map(ItemStack::copy).toList();
    }

    ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : coins) list.add(stack.save(registries));
        return list;
    }

    void load(ListTag list, HolderLookup.Provider registries) {
        coins.clear();
        for (Tag tag : list) {
            ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) tag);
            if (!stack.isEmpty()) coins.add(stack);
        }
    }
}
