package com.trtr.semiconductor;

import com.trtr.chem.Mixture;
import com.trtr.chemworks.ChromeSalts;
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

/** 感光胶：骨头熬的胶里加一撮铬酸盐，见光的地方变硬，不再化进水里。照相制版用了一百年的老方子（Talbot 1852）。 */
public class PhotoresistRecipe extends CustomRecipe {
    public static final int COUNT = 16;
    private static final double USED = 0.02;

    public PhotoresistRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static double chromate(ItemStack stack) {
        if (FluidItems.capacity(stack) > 0) return 0;
        Mixture mixture = Compositions.of(stack);
        double amount = mixture.amountOf(ChromeSalts.SODIUM_CHROMATE);
        return amount >= 0.8 * mixture.totalMoles() ? amount : 0;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int bones = 0;
        int salts = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(Items.BONE)) bones++;
            else if (chromate(stack) >= USED) salts++;
            else return false;
        }
        return bones == 1 && salts == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return new ItemStack(SemiconductorModule.PHOTORESIST.get(), COUNT);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty() || stack.is(Items.BONE)) continue;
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
        return SemiconductorModule.PHOTORESIST_MIXING.get();
    }
}
