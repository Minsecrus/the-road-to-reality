package com.trtr.lime;

import java.util.function.Function;
import java.util.function.Predicate;

import com.trtr.process.WareFiring;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;

/** 窑里的格位：每格一叠物品和它的保温计时。陶窑式的装入、取出、保温转变。 */
final class WareSlots {
    private final NonNullList<ItemStack> items;
    private final double[] soak;
    private final int limit;

    WareSlots(int slots, int limit) {
        this.items = NonNullList.withSize(slots, ItemStack.EMPTY);
        this.soak = new double[slots];
        this.limit = limit;
    }

    int size() {
        return items.size();
    }

    ItemStack get(int slot) {
        return items.get(slot);
    }

    void set(int slot, ItemStack stack) {
        items.set(slot, stack);
        soak[slot] = 0;
    }

    /** 装着的东西当一份料：要吃多少热。 */
    public com.trtr.chem.Mixture heatLoad() {
        return com.trtr.component.HeatLoad.of(items);
    }

    /** 同上，只算窑膛第 tier 层的那几格。 */
    public com.trtr.chem.Mixture heatLoad(int tier, java.util.function.IntUnaryOperator tiers) {
        com.trtr.chem.Mixture all = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        for (int slot = 0; slot < items.size(); slot++) {
            if (!items.get(slot).isEmpty() && tiers.applyAsInt(slot) == tier) all = all.plusAll(com.trtr.component.HeatLoad.of(items.get(slot)));
        }
        return all;
    }

    /** 交给试算的一炉：空格是 null，抄出来的，动不着真的。 */
    WareFiring<ItemStack>.Load trial(WareFiring<ItemStack> firing, java.util.function.IntUnaryOperator tiers, com.trtr.process.FurnaceParams params) {
        java.util.List<ItemStack> wares = new java.util.ArrayList<>();
        for (ItemStack stack : items) wares.add(stack.isEmpty() ? null : stack.copy());
        return firing.load(wares, soak, tiers, params);
    }

    int count() {
        return items.stream().mapToInt(ItemStack::getCount).sum();
    }

    boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    /** 装入尽可能多的件数（只用前 usable 格），返回装入了多少。 */
    int insert(ItemStack stack, int usable) {
        int moved = 0;
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int slot = 0; slot < Math.min(usable, items.size()) && !stack.isEmpty(); slot++) {
                ItemStack present = items.get(slot);
                boolean merge = pass == 0 && !present.isEmpty() && ItemStack.isSameItemSameComponents(present, stack);
                boolean fresh = pass == 1 && present.isEmpty();
                if (!merge && !fresh) continue;
                int room = Math.min(limit, stack.getMaxStackSize()) - present.getCount();
                int count = Math.min(room, stack.getCount());
                if (count <= 0) continue;
                soak[slot] = WareFiring.diluted(soak[slot], present.getCount(), count);
                if (fresh) {
                    items.set(slot, stack.split(count));
                } else {
                    present.grow(count);
                    stack.shrink(count);
                }
                moved += count;
            }
        }
        return moved;
    }

    double soaked(int slot) {
        return soak[slot];
    }

    /** 往这一格里放至多 most 件：空着，或者是同样的东西。返回放了几件。 */
    int insertAt(int slot, ItemStack stack, int most) {
        ItemStack present = items.get(slot);
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, stack)) return 0;
        int count = Math.min(Math.min(most, stack.getCount()), Math.min(limit, stack.getMaxStackSize()) - present.getCount());
        if (count <= 0) return 0;
        soak[slot] = WareFiring.diluted(soak[slot], present.getCount(), count);
        if (present.isEmpty()) {
            items.set(slot, stack.split(count));
        } else {
            present.grow(count);
            stack.shrink(count);
        }
        return count;
    }

    /** 从这一格取至多 most 件。 */
    ItemStack take(int slot, int most) {
        ItemStack taken = items.get(slot).split(most);
        if (items.get(slot).isEmpty()) set(slot, ItemStack.EMPTY);
        return taken;
    }

    boolean any(Predicate<ItemStack> test) {
        return items.stream().anyMatch(stack -> !stack.isEmpty() && test.test(stack));
    }

    /** 取出一格：先取已完成的。 */
    ItemStack takeOut(Predicate<ItemStack> finished) {
        int chosen = -1;
        for (int slot = 0; slot < items.size(); slot++) {
            if (items.get(slot).isEmpty()) continue;
            chosen = slot;
            if (finished.test(items.get(slot))) break;
        }
        if (chosen < 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = items.get(chosen);
        set(chosen, ItemStack.EMPTY);
        return taken;
    }

    /** 一秒：照 wares 的规则在这座炉子里保温，第 slot 格在窑膛的 tiers(slot) 层；fired 在一格物品转变的那一刻收到（转变前, 转变后）。 */
    void step(com.trtr.process.FurnaceModel furnace, java.util.function.IntUnaryOperator tiers, boolean smothered, WareFiring.Wares<ItemStack> wares,
            java.util.function.BiConsumer<ItemStack, ItemStack> fired) {
        WareFiring.soak(items, soak, furnace, tiers, smothered, wares, fired);
    }

    /** 把每一格换成 change 给出的物品（null 表示不动）；返回动了几格。计时不清零。 */
    int replace(Function<ItemStack, ItemStack> change) {
        int changed = 0;
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack next = items.get(slot).isEmpty() ? null : change.apply(items.get(slot));
            if (next != null) {
                items.set(slot, next);
                changed++;
            }
        }
        return changed;
    }

    /** 清空并返回全部物品。 */
    NonNullList<ItemStack> removeAll() {
        NonNullList<ItemStack> all = NonNullList.create();
        for (int slot = 0; slot < items.size(); slot++) {
            if (!items.get(slot).isEmpty()) all.add(items.get(slot));
            set(slot, ItemStack.EMPTY);
        }
        return all;
    }

    /** 清空第 usable 格之后的格位（内膛变小了），返回被挤出来的物品。 */
    NonNullList<ItemStack> removeBeyond(int usable) {
        NonNullList<ItemStack> all = NonNullList.create();
        for (int slot = Math.max(0, usable); slot < items.size(); slot++) {
            if (!items.get(slot).isEmpty()) all.add(items.get(slot));
            set(slot, ItemStack.EMPTY);
        }
        return all;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putIntArray("soak_ms", WareFiring.milliseconds(soak));
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
        WareFiring.recall(soak, tag.getIntArray("soak_ms"), tag.getIntArray("soak"));
    }
}
