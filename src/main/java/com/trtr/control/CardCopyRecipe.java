package com.trtr.control;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 抄一张程序卡：写过的一张和空白的一张放在一起，抄完原卡还在手里，和抄书一样。 */
public class CardCopyRecipe extends CustomRecipe {
    public CardCopyRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack written(CraftingInput input) {
        ItemStack written = ItemStack.EMPTY;
        int blanks = 0, others = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (ProgramCardItem.written(stack) && written.isEmpty()) written = stack;
            else if (ProgramCardItem.blank(stack)) blanks++;
            else others++;
        }
        return others == 0 && blanks == 1 && !written.isEmpty() ? written : ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !written(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack written = written(input);
        return written.isEmpty() ? ItemStack.EMPTY : written.copyWithCount(1);
    }

    /** 写过的那张留在格子里。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (ProgramCardItem.written(stack)) left.set(slot, stack.copyWithCount(1));
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ControlModule.CARD_COPY.get();
    }
}
