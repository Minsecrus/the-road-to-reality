package com.trtr.grid;

import com.trtr.component.Compositions;
import com.trtr.electric.ConductorRecipe;
import com.trtr.electric.ElectricModule;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.PowerLines;
import com.trtr.ropeway.RopewayModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 拉架空线。瓷瓶在杆上，不用搭在线里：
 *
 * <pre>
 * 1 块金属 + 拉丝板         → 1 卷架空线（拉丝板留下），线带着金属的成分和重量，至少要一锭
 * 8 卷铝线 + 1 卷钢丝绳     → 8 卷钢芯铝线
 * </pre>
 */
public class CoilRecipe extends CustomRecipe {
    /** 一卷钢丝绳绞进几卷铝线：六股铝包一股钢的线里钢占三成多的重量，一卷铝线 270 g，一卷钢丝绳两锭铁分给八卷，每卷 140 g。 */
    public static final int CORED = 8;
    private static final double CORE_IRON_MOL = 2 * Compositions.INGOT_MOL / CORED;

    public CoilRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 一块料拉出的一卷线。 */
    public static ItemStack coil(ItemStack stock) {
        return Compositions.with(GridModule.CONDUCTOR_COIL.get(), Compositions.of(stock));
    }

    /** 八卷铝线绞上钢芯。 */
    public static ItemStack cored(ItemStack aluminium) {
        Mixture metal = Compositions.of(aluminium).plus(TRTRSubstances.IRON, CORE_IRON_MOL);
        ItemStack coil = Compositions.with(GridModule.STEEL_CORED_COIL.get(), metal);
        coil.setCount(CORED);
        return coil;
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack stock = ItemStack.EMPTY, coil = ItemStack.EMPTY;
        int metal = 0, plates = 0, coils = 0, ropes = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ElectricModule.DRAW_PLATE.get())) {
                plates++;
            } else if (stack.is(RopewayModule.WIRE_ROPE.get())) {
                ropes++;
            } else if (stack.is(GridModule.CONDUCTOR_COIL.get()) && (coil.isEmpty() || ItemStack.isSameItemSameComponents(coil, stack))) {
                coil = stack;
                coils++;
            } else if (!stack.is(GridModule.CONDUCTOR_COIL.get()) && !stack.is(GridModule.STEEL_CORED_COIL.get()) && ConductorRecipe.isConductorStock(stack)
                    && Compositions.of(stack).totalMoles() >= Compositions.INGOT_MOL - 0.01) {
                stock = stack;
                metal++;
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (metal == 1 && plates == 1 && coils + ropes == 0) return coil(stock);
        boolean aluminium = !coil.isEmpty() && PowerLines.Conductor.of(Compositions.of(coil)) == PowerLines.Conductor.ALUMINIUM;
        return aluminium && coils == CORED && ropes == 1 && metal + plates == 0 ? cored(coil) : ItemStack.EMPTY;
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
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            if (input.getItem(i).is(ElectricModule.DRAW_PLATE.get())) remaining.set(i, input.getItem(i).copyWithCount(1));
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return GridModule.COIL_DRAWING.get();
    }
}
