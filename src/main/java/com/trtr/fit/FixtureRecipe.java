package com.trtr.fit;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.MachineTools;
import com.trtr.process.Size;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 做夹具：照着做好的首件，拿两块铁板和一把钉子（当螺栓）围出定位的面和压板。首件还给你；它夹得多正，夹具就多正。 */
public class FixtureRecipe extends CustomRecipe {
    private static final int PLATES = 2;

    public FixtureRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 要上刨床、镗床找正了才能切的零件。 */
    public static List<Item> held() {
        return List.of(IronworksModule.CUT_GEAR.get(), IronworksModule.MACHINED_FRAME.get(), IronworksModule.BORED_CYLINDER.get(), com.trtr.steel.SteelModule.FORGING_DIE.get());
    }

    @Nullable
    private static ItemStack sample(CraftingInput input) {
        ItemStack sample = null;
        int plates = 0, bolts = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (Workpieces.isPlate(stack)) plates++;
            else if (stack.is(ForgeModule.IRON_NAILS.get())) bolts++;
            else if (sample == null && held().contains(stack.getItem())) sample = stack;
            else return null;
        }
        return plates == PLATES && bolts == 1 ? sample : null;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return sample(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack sample = sample(input);
        if (sample == null) return ItemStack.EMPTY;
        Mixture metal = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : input.items()) if (!stack.isEmpty() && stack != sample) metal = metal.plusAll(Compositions.of(stack));
        ItemStack fixture = new ItemStack(FitModule.FIXTURE.get());
        fixture.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(metal));
        fixture.set(FitModule.HOLDS.get(), BuiltInRegistries.ITEM.getKey(sample.getItem()).toString());
        fixture.set(FitModule.SIZE.get(), Size.of(0, MachineTools.fixtureError(Parts.feature(sample) == null ? MachineTools.BY_EYE : Parts.size(sample).form())));
        return fixture;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        ItemStack sample = sample(input);
        for (int slot = 0; slot < input.size(); slot++) if (sample != null && input.getItem(slot) == sample) left.set(slot, sample.copyWithCount(1));
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 4;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return FitModule.FIXTURE_MAKING.get();
    }
}
