package com.trtr.latechem;

import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.process.PlatinumRecovery;
import com.trtr.synthesis.PlatinumGauzeRecipe;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 接触法的铂网（chemworks 的 platinum_net，0.1 mol 铂）：铂粒合计够 0.1 mol，过一遍拉丝板拉成丝织成网。
 * 拉丝板留下，多出的铂并成一粒留在格子里。不带拉丝板的同样几粒铂是氨氧化的细铂网（PlatinumGauzeRecipe）。
 */
public class PlatinumNetRecipe extends CustomRecipe {
    public PlatinumNetRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 格子里铂粒的成分之和；没有恰好一块拉丝板、或混进别的东西返回 null。 */
    private static Mixture total(CraftingInput input) {
        Mixture sum = Mixture.empty(Heat.AMBIENT_K);
        int plates = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ElectricModule.DRAW_PLATE.get())) {
                plates++;
            } else if (PlatinumGauzeRecipe.isPlatinum(stack)) {
                sum = sum.plusAll(Compositions.of(stack));
            } else {
                return null;
            }
        }
        return plates == 1 && sum.amountOf(LateChemSubstances.PLATINUM) >= PlatinumRecovery.NET_PLATINUM_MOL - 1e-9 ? sum : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return total(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return total(input) == null ? ItemStack.EMPTY : new ItemStack(ChemWorksModule.PLATINUM_NET.get());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        Mixture total = total(input);
        if (total == null) return remaining;
        Mixture surplus = total.scaled(1 - PlatinumRecovery.NET_PLATINUM_MOL / total.amountOf(LateChemSubstances.PLATINUM));
        boolean left = surplus.totalMoles() < 0.001;
        for (int i = 0; i < remaining.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.is(ElectricModule.DRAW_PLATE.get())) {
                remaining.set(i, stack.copyWithCount(1));
            } else if (!stack.isEmpty() && !left) {
                remaining.set(i, ElectricModule.metal(surplus));
                left = true;
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LateChemModule.NET_DRAWING.get();
    }
}
