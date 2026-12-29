package com.trtr.ironworks;

import com.trtr.process.CastIron.Casting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 造型（docs/014 铸铁）：砂箱 + 型砂 + 木模 → 砂型。木模留下反复用；砂型每次浇铸后重做。 */
public class SandMoldRecipe extends CustomRecipe {
    public SandMoldRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Casting kind(CraftingInput input) {
        int flasks = 0, sand = 0;
        Casting kind = null;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(IronworksModule.MOLDING_FLASK.get())) {
                flasks++;
            } else if (stack.is(IronworksModule.MOLDING_SAND.get())) {
                sand++;
            } else if (stack.is(IronworksModule.WOODEN_PATTERN.get()) && kind == null) {
                kind = PatternItem.kind(stack);
            } else {
                return null;
            }
        }
        return flasks == 1 && sand == 1 ? kind : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return kind(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Casting kind = kind(input);
        return kind == null ? ItemStack.EMPTY : IronworksModule.sandMold(kind);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < remaining.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.is(IronworksModule.WOODEN_PATTERN.get())) {
                remaining.set(slot, stack.copyWithCount(1));
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return IronworksModule.SAND_MOLD_RECIPE.get();
    }
}
