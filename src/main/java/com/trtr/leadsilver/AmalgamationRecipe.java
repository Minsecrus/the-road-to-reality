package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.MERCURY;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.Cupellation;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 汞齐法提金银（docs/013 汞）：一瓶汞和一份碎矿、精矿（要有游离的金或银）合在一起，汞把矿里九成的贵金属裹成汞齐，
 * 脉石不要了，瓶子留下。汞齐进蒸馏罐蒸掉汞（收回九成，其余成汞蒸气），罐里剩下金银，清残渣取出。
 */
public class AmalgamationRecipe extends CustomRecipe {
    /** 汞裹得住的贵金属份额。 */
    public static final double RECOVERY = 0.9;

    public AmalgamationRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static Mixture noble(ItemStack ore) {
        if (!ore.is(TRTRItems.CRUSHED_ORE.get()) && !ore.is(TRTRItems.ORE_CONCENTRATE.get())) {
            return null;
        }
        Mixture metals = Compositions.of(ore).filter(substance -> substance.id().equals("gold") || substance.id().equals("silver"));
        return Cupellation.noble(metals) > 1e-6 ? metals : null;
    }

    private static Mixture amalgam(CraftingInput input) {
        Mixture noble = null;
        int flasks = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(LeadSilverModule.MERCURY_FLASK.get())) {
                flasks++;
            } else if (noble == null && noble(stack) != null) {
                noble = noble(stack);
            } else {
                return null;
            }
        }
        return flasks == 1 && noble != null
                ? noble.scaled(RECOVERY).plus(MERCURY, LeadSilverModule.MERCURY_FLASK_MOL).atTemperature(Heat.AMBIENT_K) : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return amalgam(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Mixture amalgam = amalgam(input);
        return amalgam == null ? ItemStack.EMPTY : Compositions.with(LeadSilverModule.AMALGAM.get(), amalgam);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            if (input.getItem(slot).is(LeadSilverModule.MERCURY_FLASK.get())) left.set(slot, new ItemStack(Items.GLASS_BOTTLE));
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return LeadSilverModule.AMALGAMATION.get();
    }
}
