package com.trtr.forge;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 装渗碳盒：空盒 + 一件熟铁 + 一块木炭，可再加一份骨粉催渗。工件原样封在盒里。 */
public class CarburisingPackRecipe extends CustomRecipe {
    public CarburisingPackRecipe(CraftingBookCategory category) {
        super(category);
    }

    private record Parts(ItemStack piece, boolean catalyst) {}

    private static Parts parts(CraftingInput input) {
        ItemStack piece = ItemStack.EMPTY;
        int boxes = 0, charcoal = 0, boneMeal = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ForgeModule.CARBURISING_BOX.get()) && !CarburisingBoxItem.isPacked(stack)) {
                boxes++;
            } else if (stack.is(Items.CHARCOAL) || stack.is(com.trtr.life.LifeModule.CHARCOAL_POWDER.get())) {
                charcoal++;
            } else if (stack.is(Items.BONE_MEAL)) {
                boneMeal++;
            } else if (CarburisingBoxItem.carburisable(stack) && piece.isEmpty()) {
                piece = stack;
            } else {
                return null;
            }
        }
        return boxes == 1 && charcoal == 1 && boneMeal <= 1 && !piece.isEmpty() ? new Parts(piece, boneMeal == 1) : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return parts(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Parts parts = parts(input);
        return parts == null ? ItemStack.EMPTY : CarburisingBoxItem.pack(parts.piece(), parts.catalyst());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeModule.CARBURISING_PACK.get();
    }
}
