package com.trtr.chemworks;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.VanadiumRules;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 提钒料：一份钒渣粉配够焙透它的纯碱（渣里 1 mol 钒尖晶石要 1 mol）。成分原样相加。 */
public class VanadiumChargeRecipe extends CustomRecipe {
    public VanadiumChargeRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        Mixture slag = null;
        Mixture soda = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ChemWorksModule.GROUND_VANADIUM_SLAG.get()) && slag == null) {
                slag = Compositions.of(stack);
            } else if (stack.is(ChemWorksModule.SODA_ASH.get())) {
                soda = soda.plusAll(Compositions.of(stack));
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (slag == null || soda.amountOf(FluidSubstances.SODIUM_CARBONATE) + 1e-9 < VanadiumRules.sodaFor(slag) || soda.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return Compositions.with(ChemWorksModule.VANADIUM_CHARGE.get(), slag.plusAll(soda));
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
        return ChemWorksModule.VANADIUM_CHARGE_MIXING.get();
    }
}
