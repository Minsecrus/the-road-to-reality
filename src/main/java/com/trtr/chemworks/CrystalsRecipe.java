package com.trtr.chemworks;

import java.util.List;
import java.util.function.Supplier;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.environment.EnvironmentModule;
import com.trtr.fluid.FluidModule;
import com.trtr.life.LifeModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 一包晶体整理成成品物品：按主要成分折件数（硝石、明矾、芒硝、纯碱、烧碱、硫酸铵、过磷酸钙、硫化钙废渣）。
 * 不够一件或者成分太杂就配不出来；多出的零头在整理时损失。
 */
public class CrystalsRecipe extends CustomRecipe {
    /** 一条换算：这种物质每件多少 mol、至少占多少（摩尔分数），映到哪个物品。 */
    private record Mapping(Supplier<Substance> substance, double molPerItem, double minFraction, Supplier<ItemLike> item) {}

    /** 顺序即优先级：过磷酸钙里石膏占大头，必须排在前面。 */
    private static final List<Mapping> MAPPINGS = List.of(
            new Mapping(() -> ChemWorksSubstances.MONOCALCIUM_PHOSPHATE, 1, 0.2, () -> LifeModule.SUPERPHOSPHATE.get()),
            new Mapping(() -> ChemWorksSubstances.CALCIUM_SULFIDE, 2, 0.5, () -> EnvironmentModule.SULFIDE_WASTE.get()),
            new Mapping(() -> FluidSubstances.POTASSIUM_NITRATE, 1, 0.8, () -> ChemWorksModule.SALTPETER.get()),
            new Mapping(() -> FluidSubstances.ALUM, 1, 0.8, () -> LifeModule.ALUM.get()),
            new Mapping(() -> FluidSubstances.SODIUM_SULFATE, 2, 0.6, () -> ChemWorksModule.SALT_CAKE.get()),
            new Mapping(() -> FluidSubstances.SODIUM_CARBONATE, 1, 0.6, () -> ChemWorksModule.SODA_ASH.get()),
            new Mapping(() -> FluidSubstances.SODIUM_HYDROXIDE, 2, 0.6, () -> ChemWorksModule.CAUSTIC_SODA.get()),
            new Mapping(() -> ChemWorksSubstances.AMMONIUM_SULFATE, 1, 0.6, () -> LifeModule.AMMONIUM_SULFATE.get()));

    public CrystalsRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack convert(CraftingInput input) {
        ItemStack crystals = ItemStack.EMPTY;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) {
                continue;
            }
            if (!stack.is(FluidModule.CRYSTALS.get()) || !crystals.isEmpty()) {
                return ItemStack.EMPTY;
            }
            crystals = stack;
        }
        if (crystals.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Mixture contents = Compositions.of(crystals);
        double total = contents.totalMoles();
        if (total <= 0) {
            return ItemStack.EMPTY;
        }
        for (Mapping mapping : MAPPINGS) {
            Substance substance = mapping.substance().get();
            double amount = contents.amountOf(substance);
            int count = (int) Math.floor(amount / mapping.molPerItem() + 1e-9);
            if (count >= 1 && amount / total + 1e-9 >= mapping.minFraction()) {
                return new ItemStack(mapping.item().get(), Math.min(64, count));
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !convert(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return convert(input);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ChemWorksModule.CHEM_CRYSTALS.get();
    }
}
