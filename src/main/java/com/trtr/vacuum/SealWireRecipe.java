package com.trtr.vacuum;

import com.trtr.electric.ElectricModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 拉封接丝：芯料 + 铜锭（露在外面的引线，镍钢还要拿它包皮）+ 拉丝板 → 16 根。拉丝板留下。 */
public class SealWireRecipe extends CustomRecipe {
    public static final int WIRES = 16;

    public SealWireRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        SealWire wire = null;
        int copper = 0, plates = 0, cores = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ElectricModule.DRAW_PLATE.get())) {
                plates++;
            } else if (stack.is(Items.COPPER_INGOT)) {
                copper++;
            } else {
                wire = SealWire.drawn(stack);
                if (wire == null) return ItemStack.EMPTY;
                cores++;
            }
        }
        if (copper == 2 && cores == 0) wire = SealWire.drawn(new ItemStack(Items.COPPER_INGOT));
        else if (copper != 1 || cores != 1) return ItemStack.EMPTY;
        return plates == 1 ? made(wire) : ItemStack.EMPTY;
    }

    public static ItemStack made(SealWire wire) {
        ItemStack stack = new ItemStack(VacuumModule.SEAL_WIRE.get(), WIRES);
        stack.set(VacuumModule.SEAL.get(), wire);
        return stack;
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
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            if (input.getItem(i).is(ElectricModule.DRAW_PLATE.get())) remaining.set(i, input.getItem(i).copyWithCount(1));
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return VacuumModule.SEAL_WIRE_DRAWING.get();
    }
}
