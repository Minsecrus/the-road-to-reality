package com.trtr.steel;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.DieForging;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 模坯：四根熔炼过的钢和一件样品，照样品画好线。样品留下。再上刨床刻出型腔。 */
public class DieBlankRecipe extends CustomRecipe {
    public DieBlankRecipe(CraftingBookCategory category) {
        super(category);
    }

    private record Plan(Dies.Shape shape, Mixture steel) {}

    @Nullable
    private static Plan plan(CraftingInput input) {
        Dies.Shape shape = null;
        Mixture steel = null;
        int bars = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (Workpieces.isBar(stack) && Workpieces.stock(stack).bars() == 1 && IronworksModule.cleanSteel(stack)) {
                bars++;
                steel = steel == null ? Compositions.of(stack) : steel.plusAll(Compositions.of(stack));
            } else if (shape == null && Dies.copied(stack) != null) {
                shape = Dies.copied(stack);
            } else {
                return null;
            }
        }
        return shape == null || bars != DieForging.DIE_BARS ? null : new Plan(shape, steel);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return plan(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Plan plan = plan(input);
        if (plan == null) return ItemStack.EMPTY;
        ItemStack blank = Compositions.with(SteelModule.DIE_BLANK.get(), plan.steel());
        blank.set(SteelModule.DIE.get(), plan.shape().key());
        return blank;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) if (!Workpieces.isBar(input.getItem(i))) remaining.set(i, input.getItem(i).copyWithCount(Math.min(1, input.getItem(i).getCount())));
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height > DieForging.DIE_BARS;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SteelModule.DIE_BLANK_RECIPE.get();
    }
}
