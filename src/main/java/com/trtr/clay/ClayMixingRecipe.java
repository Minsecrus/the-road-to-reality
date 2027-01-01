package com.trtr.clay;

import com.trtr.TRTRItems;
import com.trtr.process.ClayBody;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 和泥：合成格里放几份黏土、几份掺料，放多少就是什么泥，一份不少地出来。三比一的那种另有一张普通配方，给配方书和查看器看。 */
public class ClayMixingRecipe extends CustomRecipe {
    public ClayMixingRecipe(CraftingBookCategory category) {
        super(category);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ClayBody body = Clays.kneaded(input.items());
        // Three of river clay and one of grit has an ordinary recipe of its own, and what it makes remembers its grit all the same.
        return body != null && !(input.ingredientCount() == 4 && body.clay() == ClayBody.Clay.RIVER && body.temper() == ClayBody.USUAL.temper());
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ClayBody body = Clays.kneaded(input.items());
        return body == null ? ItemStack.EMPTY : Clays.with(new ItemStack(TRTRItems.TEMPERED_CLAY.get(), input.ingredientCount()), body);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ClayModule.CLAY_MIXING.get();
    }
}
