package com.trtr.latechem;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 铁条修成铁锭：一根铁条 10 mol 铁，修成一块铁锭；几根叠成的坯料出几块。
 * 铁锭带着铁条的成分（碳、磷、硫、夹渣原样），所以铁锭进任何按成分收料的设备都和那根铁条一样，
 * 修一刀洗不掉磷和渣。
 */
public class IngotTrimRecipe extends CustomRecipe {
    public IngotTrimRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack bar(CraftingInput input) {
        ItemStack bar = ItemStack.EMPTY;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!bar.isEmpty() || !Workpieces.isBar(stack)) return ItemStack.EMPTY;
            bar = stack;
        }
        return bar;
    }

    /** 一件铁条修出的铁锭。 */
    public static ItemStack ingots(ItemStack bar) {
        int bars = Math.max(1, Workpieces.stock(bar).bars());
        ItemStack ingots = new ItemStack(Items.IRON_INGOT, bars);
        if (bar.has(TRTRComponents.COMPOSITION.get())) {
            Mixture each = Compositions.of(bar).scaled(1.0 / bars);
            ingots.set(TRTRComponents.COMPOSITION.get(), Composition.of(each.withoutGases()));
        }
        return com.trtr.ironworks.Castings.with(ingots, com.trtr.ironworks.Castings.flaw(bar));
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !bar(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack bar = bar(input);
        return bar.isEmpty() ? ItemStack.EMPTY : ingots(bar);
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(Items.IRON_INGOT);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LateChemModule.INGOT_TRIM.get();
    }
}
