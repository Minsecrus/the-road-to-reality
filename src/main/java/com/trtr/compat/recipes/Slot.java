package com.trtr.compat.recipes;

import java.util.List;

/** 一个格位：可以互相替代的若干种物品（轮流显示）。 */
public record Slot(List<StackRef> options) {
    public Slot {
        options = List.copyOf(options);
    }

    public static Slot of(StackRef... options) {
        return new Slot(List.of(options));
    }

    public static Slot of(String itemId, int count) {
        return of(StackRef.of(itemId, count));
    }
}
