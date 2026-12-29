package com.trtr.environment;

import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 黄铁矿烧渣制铁红（docs/018 废物利用）：两份烧渣（碎矿或精矿，Fe2O3 占四分之一以上、生芯不多、不含炭；赤铁矿粉也算）
 * 研在一起，出两份铁红颜料。生的硫化矿不行，掺了炭的是磁化焙烧的配料。
 */
public class IronRedRecipe extends CustomRecipe {
    /** 烧渣里 Fe2O3 至少占这么多（摩尔比）；堆烧的黄铁矿（八成半烧透，连脉石）约 0.27。 */
    public static final double MIN_HEMATITE = 0.25;
    /** 没烧透的硫化物最多是 Fe2O3 的这么多倍：堆烧留下的生芯可以，生矿不行。 */
    public static final double MAX_RAW_PER_HEMATITE = 0.5;

    public IronRedRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 是不是烧透的黄铁矿烧渣。 */
    public static boolean isCinder(ItemStack stack) {
        if (!stack.is(TRTRItems.CRUSHED_ORE.get()) && !stack.is(TRTRItems.ORE_CONCENTRATE.get())) {
            return false;
        }
        Mixture cinder = Compositions.of(stack);
        double hematite = cinder.amountOf(TRTRSubstances.HEMATITE);
        if (cinder.isEmpty() || cinder.purityOf(TRTRSubstances.HEMATITE) < MIN_HEMATITE || cinder.contains(TRTRSubstances.CARBON)) {
            return false;
        }
        double sulfides = 0;
        for (Substance substance : cinder.components()) {
            if (substance.formula().atoms().containsKey(com.trtr.chem.Element.S)) {
                sulfides += cinder.amountOf(substance);
            }
        }
        return sulfides <= MAX_RAW_PER_HEMATITE * hematite;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int cinders = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!isCinder(stack)) return false;
            cinders++;
        }
        return cinders == 2;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return new ItemStack(EnvironmentModule.IRON_RED.get(), 2);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return EnvironmentModule.IRON_RED_RECIPE.get();
    }
}
