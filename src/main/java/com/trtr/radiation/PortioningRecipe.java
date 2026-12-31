package com.trtr.radiation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 把一堆散料分成一份一份有名字的东西：沉出来的硫化锌、还原出来的二氧化铀、提纯过的石墨……
 * 有多少料就出多少份，零头在分的时候损失；料不够纯，分出来的份也带着杂质。
 */
public class PortioningRecipe extends CustomRecipe {
    /** 一份要多少 mol；one：一份的成分 → 成品，不合用返回空。 */
    private record Portion(Function<Mixture, Double> have, double mol, Function<Mixture, ItemStack> one) {}

    private static final List<Portion> PORTIONS = new ArrayList<>();

    /** 扩展点。have：这堆料里那样东西有多少 mol，不是这种料返回 0。先登记的先认。 */
    public static synchronized void register(Function<Mixture, Double> have, double mol, Function<Mixture, ItemStack> one) {
        PORTIONS.add(new Portion(have, mol, one));
    }

    public PortioningRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack heap = ItemStack.EMPTY;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!heap.isEmpty() || FluidItems.capacity(stack) > 0) return ItemStack.EMPTY;
            heap = stack;
        }
        Mixture mixture = heap.isEmpty() ? Mixture.empty(com.trtr.chem.Heat.AMBIENT_K) : Compositions.of(heap);
        if (mixture.isEmpty()) return ItemStack.EMPTY;
        for (Portion portion : PORTIONS) {
            double have = portion.have.apply(mixture);
            int count = (int) Math.floor(have / portion.mol + 1e-6);
            if (count < 1) continue;
            ItemStack one = portion.one.apply(mixture.scaled(portion.mol / have));
            if (one.isEmpty() || one.is(heap.getItem())) continue;
            return one.copyWithCount(Math.min(count, one.getMaxStackSize()));
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !result(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result(input);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return RadiationModule.PORTIONING.get();
    }
}
