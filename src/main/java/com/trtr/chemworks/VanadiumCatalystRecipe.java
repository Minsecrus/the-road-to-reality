package com.trtr.chemworks;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidModule;
import com.trtr.geology.GeologyModule;
import com.trtr.lime.LimeModule;
import com.trtr.process.VanadiumRules;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 钒触媒：五氧化二钒晶体（可以几包）+ 一份钾碱 + 一块硅藻土，每 0.5 mol V2O5 出一份。 */
public class VanadiumCatalystRecipe extends CustomRecipe {
    public VanadiumCatalystRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        Mixture oxide = Mixture.empty(Heat.AMBIENT_K);
        int potash = 0;
        int carrier = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(FluidModule.CRYSTALS.get())) {
                oxide = oxide.plusAll(Compositions.of(stack));
            } else if (stack.is(LimeModule.POTASH.get())) {
                potash++;
            } else if (stack.is(GeologyModule.DIATOMITE.asItem())) {
                carrier++;
            } else {
                return ItemStack.EMPTY;
            }
        }
        int count = potash == 1 && carrier == 1 ? VanadiumRules.catalysts(oxide) : 0;
        return count == 0 ? ItemStack.EMPTY : new ItemStack(ChemWorksModule.VANADIUM_CATALYST.get(), count);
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
        return ChemWorksModule.VANADIUM_CATALYST_MIXING.get();
    }
}
