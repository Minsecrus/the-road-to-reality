package com.trtr.reactor;

import com.trtr.TRTRComponents;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 一根铀棒或一管氧化物芯块，套上一只铝罐，焊死：燃料棒的成分就是里面那份铀的成分，杂质一起封了进去。 */
public class CanningRecipe extends CustomRecipe {
    public CanningRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack fuel = ItemStack.EMPTY;
        int cans = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ReactorModule.FUEL_CAN.get())) cans++;
            else if (fuel.isEmpty() && (stack.is(ReactorModule.URANIUM_ROD.get()) || stack.is(ReactorModule.URANIUM_PELLETS.get()))) fuel = stack;
            else return ItemStack.EMPTY;
        }
        if (cans != 1 || fuel.isEmpty()) return ItemStack.EMPTY;
        ItemStack slug = new ItemStack(fuel.is(ReactorModule.URANIUM_ROD.get()) ? ReactorModule.METAL_SLUG.get() : ReactorModule.OXIDE_SLUG.get());
        if (fuel.has(TRTRComponents.COMPOSITION.get())) slug.set(TRTRComponents.COMPOSITION.get(), fuel.get(TRTRComponents.COMPOSITION.get()));
        return slug;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !result(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result(input);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ReactorModule.CANNING.get();
    }
}
