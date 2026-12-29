package com.trtr.chemworks;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.fluid.FluidItems;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.lime.LimeModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 化验试剂（docs/022：需要硝酸）：一只玻璃瓶 + 一件盛着至少 1 mol 硝酸的容器，分装成 4 份试剂。
 * 容器留在台上，里面少了那 1 mol 酸对应的那一股。
 */
public class AssayReagentRecipe extends CustomRecipe {
    public static final double NITRIC_MOL = 1;
    public static final int REAGENTS = 4;

    public AssayReagentRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static boolean acidVessel(ItemStack stack) {
        return FluidItems.capacity(stack) > 0
                && FluidItems.content(stack).solutes().amountOf(FluidSubstances.NITRIC_ACID) + 1e-9 >= NITRIC_MOL;
    }

    private static boolean valid(CraftingInput input) {
        int flasks = 0;
        int vessels = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (stack.is(LimeModule.GLASS_FLASK.get())) {
                flasks++;
            } else if (acidVessel(stack)) {
                vessels++;
            } else {
                return false;
            }
        }
        return flasks == 1 && vessels == 1;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return valid(input);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return valid(input) ? new ItemStack(KnowledgeModule.ASSAY_REAGENT.get(), REAGENTS) : ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (!acidVessel(stack)) {
                continue;
            }
            Solution content = FluidItems.content(stack);
            double fraction = NITRIC_MOL / content.solutes().amountOf(FluidSubstances.NITRIC_ACID);
            ItemStack vessel = stack.copyWithCount(1);
            FluidItems.setContent(vessel, fraction >= 1 - 1e-9 ? Solution.EMPTY : content.scaled(1 - fraction));
            remaining.set(slot, vessel);
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ChemWorksModule.ASSAY_MIXING.get();
    }
}
