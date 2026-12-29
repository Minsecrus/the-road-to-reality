package com.trtr.dressing;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.CharcoalHeap;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 磁化焙烧的配料（docs/019 磁选、焙烧）：一份含赤铁矿的碎矿或精矿 + 一块木炭，把炭掺进矿里。
 * 这份料进窑烧到 700 K 以上，赤铁矿还原成磁铁矿（process.Roasting.magnetise），之后就能磁选。
 */
public class ReducingPackRecipe extends CustomRecipe {
    public ReducingPackRecipe(CraftingBookCategory category) {
        super(category);
    }

    public static boolean packable(ItemStack stack) {
        if (!stack.is(TRTRItems.CRUSHED_ORE.get()) && !stack.is(TRTRItems.ORE_CONCENTRATE.get())) {
            return false;
        }
        Mixture ore = Compositions.of(stack);
        return ore.contains(TRTRSubstances.HEMATITE) && !ore.contains(TRTRSubstances.CARBON);
    }

    /** 掺一块木炭。 */
    public static ItemStack pack(ItemStack ore) {
        ItemStack packed = ore.copyWithCount(1);
        packed.set(TRTRComponents.COMPOSITION.get(), Composition.of(
                Compositions.of(ore).plus(TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL)));
        return packed;
    }

    private static ItemStack ore(CraftingInput input) {
        ItemStack ore = ItemStack.EMPTY;
        int charcoal = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(Items.CHARCOAL)) {
                charcoal++;
            } else if (ore.isEmpty() && packable(stack)) {
                ore = stack;
            } else {
                return ItemStack.EMPTY;
            }
        }
        return charcoal == 1 ? ore : ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !ore(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack ore = ore(input);
        return ore.isEmpty() ? ItemStack.EMPTY : pack(ore);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return DressingModule.REDUCING_PACK.get();
    }
}
