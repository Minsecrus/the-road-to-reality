package com.trtr.steel;

import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 几样碎铁拢成一堆：省地方，可是混了就分不开，成分是大家的平均。 */
public class ScrapMixingRecipe extends CustomRecipe {
    public ScrapMixingRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ItemStack first = ItemStack.EMPTY;
        boolean differ = false;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!stack.is(ForgeModule.IRON_SCRAP.get())) return false;
            differ |= !first.isEmpty() && !ItemStack.isSameItemSameComponents(first, stack);
            if (first.isEmpty()) first = stack;
        }
        return differ;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Mixture all = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        int count = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            all = all.plusAll(Compositions.of(stack));
            count++;
        }
        ItemStack heap = new ItemStack(ForgeModule.IRON_SCRAP.get(), Math.max(1, count));
        heap.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(all.scaled(1.0 / Math.max(1, count))));
        return heap;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SteelModule.SCRAP_MIXING.get();
    }
}
