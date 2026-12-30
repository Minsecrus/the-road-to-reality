package com.trtr.mineworks;

import com.trtr.chem.ElectricReactions;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.FluidSubstances;
import com.trtr.fluid.FluidItems;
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
 * 镀银镜（托伦斯法）：玻璃板 + 糖 + 木棍（镜框）+ 一罐硝酸银的氨水。糖把银离子还原成一层银，附在玻璃上
 * （{@link ElectricReactions#SILVER_MIRROR}）。罐子留在格子里，溶液里少掉这面镜子用的硝酸银和氨。
 */
public class SilveringRecipe extends CustomRecipe {
    /** 一面镜子用的银，mol。 */
    public static final double SILVER_MOL = 0.1;

    public SilveringRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 够镀一面镜子的银氨溶液。 */
    public static boolean isBath(ItemStack stack) {
        if (FluidItems.capacity(stack) <= 0 || stack.getCount() != 1) return false;
        Mixture solutes = FluidItems.content(stack).solutes();
        return solutes.amountOf(ElectricSubstances.SILVER_NITRATE) >= SILVER_MOL - 1e-6
                && solutes.amountOf(FluidSubstances.AMMONIA) >= SILVER_MOL - 1e-6;
    }

    /** 镀完一面剩下的溶液：每 mol 银换 1 mol 硝铵和半 mol 葡萄糖酸，水几乎不动。 */
    public static Solution spent(Solution bath) {
        return bath.withSolutes(bath.solutes().plus(ElectricSubstances.SILVER_NITRATE, -SILVER_MOL)
                .plus(FluidSubstances.AMMONIA, -SILVER_MOL).plus(SynthesisSubstances.AMMONIUM_NITRATE, SILVER_MOL)
                .plus(ElectricSubstances.GLUCONIC_ACID, SILVER_MOL / 2));
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int pane = 0, sugar = 0, stick = 0, bath = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(Items.GLASS_PANE)) pane++;
            else if (stack.is(Items.SUGAR)) sugar++;
            else if (stack.is(Items.STICK)) stick++;
            else if (isBath(stack)) bath++;
            else return false;
        }
        return pane == 1 && sugar == 1 && stick == 1 && bath == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return new ItemStack(MineGearModule.SUN_MIRROR.get());
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < left.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (isBath(stack)) {
                ItemStack jar = stack.copyWithCount(1);
                FluidItems.setContent(jar, spent(FluidItems.content(stack)));
                left.set(slot, jar);
            }
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 4;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return MineGearModule.SILVERING.get();
    }
}
