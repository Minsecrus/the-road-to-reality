package com.trtr.leadsilver;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.Cementation;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 装渗锌坩埚：一只坩埚 + 铜锭 + 炉甘石或氧化锌料 + 木炭，各至少一件。料的成分原样封进坩埚。 */
public class BrassPackRecipe extends CustomRecipe {
    public BrassPackRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Mixture charge(CraftingInput input) {
        Mixture charge = Mixture.empty(Heat.AMBIENT_K);
        int crucibles = 0, copper = 0, zinc = 0, charcoal = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(TRTRItems.CRUCIBLE.get())) {
                crucibles++;
                continue;
            }
            if (stack.is(Items.COPPER_INGOT)) {
                copper++;
            } else if (stack.is(Items.CHARCOAL)) {
                charcoal++;
            } else if (LeadSilverModule.isOreItem(stack) && Cementation.zincSource(Compositions.of(stack))) {
                zinc++;
            } else {
                return null;
            }
            charge = charge.plusAll(Compositions.of(stack));
        }
        return crucibles == 1 && copper >= 1 && zinc >= 1 && charcoal >= 1 ? charge : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return charge(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Mixture charge = charge(input);
        return charge == null ? ItemStack.EMPTY : CementationCrucibleItem.packed(charge);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 4;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LeadSilverModule.BRASS_PACK.get();
    }
}
