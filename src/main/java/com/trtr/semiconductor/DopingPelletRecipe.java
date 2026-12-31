package com.trtr.semiconductor;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 掺杂丸：一撮磷、硼酸、砒霜、铟或镓拌进石英砂，搓成十六粒，每粒恰好一微摩尔。
 * 只用掉千分之几摩尔，剩下的留在格子里。
 */
public class DopingPelletRecipe extends CustomRecipe {
    public static final int COUNT = 16;
    /** 一次用掉的掺杂剂，mol：真正进了丸子的不到百分之一，其余沾在研钵上。 */
    private static final double USED = 0.002;

    public DopingPelletRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 这件东西几乎就是某一种掺杂剂。 */
    static Dopant source(ItemStack stack) {
        if (FluidItems.capacity(stack) > 0 || stack.isDamageableItem()) return null;
        Mixture mixture = Compositions.of(stack);
        for (var entry : mixture.asMap().entrySet()) {
            Dopant dopant = Dopant.of(entry.getKey());
            if (dopant != null && entry.getValue() >= 0.9 * mixture.totalMoles() && entry.getValue() >= USED) return dopant;
        }
        return null;
    }

    private static Dopant match(CraftingInput input) {
        Dopant found = null;
        int sand = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(Items.SAND)) {
                sand++;
                continue;
            }
            Dopant dopant = source(stack);
            if (dopant == null || found != null) return null;
            found = dopant;
        }
        return sand == 1 ? found : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return match(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Dopant dopant = match(input);
        return dopant == null ? ItemStack.EMPTY : SemiconductorModule.pellets(dopant, COUNT);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty() || stack.is(Items.SAND)) continue;
            Mixture mixture = Compositions.of(stack);
            double total = mixture.totalMoles();
            if (total > 2 * USED) left.set(i, FluidItems.crystals(mixture.scaled(1 - USED / total)));
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SemiconductorModule.DOPING_PELLETS.get();
    }
}
