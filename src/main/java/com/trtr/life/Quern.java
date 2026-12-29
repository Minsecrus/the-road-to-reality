package com.trtr.life;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 石磨盘能碾什么（docs/020）：谷物磨粉、碾赭石、碾木炭。 */
public final class Quern {
    private record Entry(Supplier<? extends Item> input, Supplier<ItemStack> output) {}

    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();

    /** 扩展点：一份输入碾成什么。 */
    public static void register(Supplier<? extends Item> input, Supplier<ItemStack> output) {
        ENTRIES.add(new Entry(input, output));
    }

    /** 碾一份的产物；不能碾返回空。 */
    public static ItemStack result(ItemStack input) {
        for (Entry entry : ENTRIES) {
            if (input.is(entry.input().get())) return entry.output().get().copy();
        }
        return ItemStack.EMPTY;
    }

    private Quern() {}
}
