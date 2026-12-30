package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;

import com.trtr.component.Compositions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** {@link StackRef} 与真实物品叠之间的转换。查看器插件只通过这里拿 ItemStack。 */
public final class Stacks {
    public static StackRef ref(ItemStack stack) {
        return StackRef.live(id(stack), stack.getCount(), stack.copy());
    }

    public static Slot slot(ItemStack stack) {
        return Slot.of(ref(stack));
    }

    public static Slot slot(List<ItemStack> options) {
        List<StackRef> refs = new ArrayList<>();
        for (ItemStack option : options) {
            if (!option.isEmpty()) refs.add(ref(option));
        }
        return new Slot(refs);
    }

    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    /** 解析成物品叠；id 没有登记时返回空叠。 */
    public static ItemStack resolve(StackRef ref) {
        if (ref.live() instanceof ItemStack live) {
            return live.copy();
        }
        if (ref.solution() != null) {
            // An acid or lye is shown in a glazed jar: that is what a player carries it in.
            ItemStack jar = new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR));
            com.trtr.fluid.FluidItems.setContent(jar, ref.solution());
            return jar;
        }
        ResourceLocation id = ResourceLocation.tryParse(ref.itemId());
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.getOptional(id).orElse(Items.AIR);
        if (item == Items.AIR) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = ref.composition() == null ? new ItemStack(item) : Compositions.with(item, ref.composition());
        stack.setCount(Math.max(1, ref.count()));
        return stack;
    }

    public static List<ItemStack> resolve(Slot slot) {
        List<ItemStack> stacks = new ArrayList<>();
        for (StackRef ref : slot.options()) {
            ItemStack stack = resolve(ref);
            if (!stack.isEmpty()) stacks.add(stack);
        }
        return stacks;
    }

    public static ItemStack icon(ProcessCategory category) {
        return resolve(StackRef.of(category.icon(), 1));
    }

    public static List<ItemStack> workstations(ProcessCategory category) {
        List<ItemStack> stacks = new ArrayList<>();
        for (String id : category.workstations()) {
            ItemStack stack = resolve(StackRef.of(id, 1));
            if (!stack.isEmpty()) stacks.add(stack);
        }
        return stacks;
    }

    private Stacks() {}
}
