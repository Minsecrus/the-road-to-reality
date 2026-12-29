package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 铂网（docs/014 氨氧化）。铂来自电解铜的阳极泥：电阻炉处理后得到的铂粒（成分以铂为主的 metal_button）。
 * 每粒只有一点，所以按量算而不是按件算：
 *
 * <pre>
 * 若干铂粒，合计铂 ≥ 0.05 mol  → 1 张铂网，多出的铂留在格子里（一粒）
 * 若干铂粒，合计不足           → 并成一粒，攒够了再织
 * </pre>
 */
public class PlatinumGauzeRecipe extends CustomRecipe {
    /** 一张铂网用的铂，mol（约 10 g）。 */
    public static final double GAUZE_PLATINUM_MOL = 0.05;
    /** 算作铂粒的纯度（摩尔分数）。 */
    public static final double MIN_PURITY = 0.9;

    public PlatinumGauzeRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 成分以铂为主的一粒金属。 */
    public static boolean isPlatinum(ItemStack stack) {
        if (!stack.is(ElectricModule.METAL_BUTTON.get())) return false;
        Mixture metal = Compositions.of(stack);
        return metal.totalMoles() > 0 && metal.amountOf(SynthesisSubstances.PLATINUM) >= MIN_PURITY * metal.totalMoles();
    }

    /** 格子里全部铂粒的成分之和；有别的东西或一粒也没有返回 null。 */
    private static Mixture total(CraftingInput input) {
        Mixture sum = Mixture.empty(Heat.AMBIENT_K);
        int grains = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!isPlatinum(stack)) return null;
            sum = sum.plusAll(Compositions.of(stack));
            grains++;
        }
        return grains == 0 ? null : sum;
    }

    private static int grains(CraftingInput input) {
        int grains = 0;
        for (ItemStack stack : input.items()) if (!stack.isEmpty()) grains++;
        return grains;
    }

    private static boolean enough(Mixture total) {
        return total.amountOf(SynthesisSubstances.PLATINUM) >= GAUZE_PLATINUM_MOL - 1e-9;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        Mixture total = total(input);
        return total != null && (enough(total) || grains(input) >= 2);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Mixture total = total(input);
        if (total == null) return ItemStack.EMPTY;
        if (enough(total)) return new ItemStack(SynthesisModule.PLATINUM_GAUZE.get());
        return grains(input) >= 2 ? ElectricModule.metal(total) : ItemStack.EMPTY;
    }

    /** 织网多出来的铂并成一粒留在第一格；并粒时什么都不留。 */
    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        Mixture total = total(input);
        if (total == null || !enough(total)) return remaining;
        Mixture surplus = total.scaled(1 - GAUZE_PLATINUM_MOL / total.amountOf(SynthesisSubstances.PLATINUM));
        if (surplus.totalMoles() < 0.001) return remaining;
        for (int i = 0; i < remaining.size(); i++) {
            if (!input.getItem(i).isEmpty()) {
                remaining.set(i, ElectricModule.metal(surplus));
                break;
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SynthesisModule.GAUZE_WEAVING.get();
    }
}
