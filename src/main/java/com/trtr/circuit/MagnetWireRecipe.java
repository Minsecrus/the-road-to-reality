package com.trtr.circuit;

import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.process.Conductors;
import com.trtr.chem.Element;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 纱包线：一段瓷瓶导线的铜再拉细，裹上棉纱，得四卷，每卷 30 m。铜是什么成分，线就是什么成分：
 * 坩埚铜绕的线圈电阻是电解铜的七倍，收音机就钝，这也是当年先有电解铜、后有好线圈的道理。
 */
public class MagnetWireRecipe extends CustomRecipe {
    public static final int SPOOLS = 4;
    private static final TagKey<Item> COTTON = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trtr", "circuit/covering"));

    public MagnetWireRecipe(CraftingBookCategory category) {
        super(category);
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack wire = ItemStack.EMPTY;
        int covering = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(COTTON)) covering++;
            else if (stack.is(ElectricModule.OVERHEAD_WIRE.asItem()) && wire.isEmpty()) wire = stack;
            else return ItemStack.EMPTY;
        }
        // Iron and aluminium are drawn no thinner than line wire here.
        if (wire.isEmpty() || covering != 1 || Conductors.massPercent(Compositions.of(wire), Element.CU) < 50) return ItemStack.EMPTY;
        return Compositions.with(CircuitModule.MAGNET_WIRE.get(), Compositions.of(wire).scaled(1.0 / SPOOLS)).copyWithCount(SPOOLS);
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
        return width * height >= 2;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return CircuitModule.MAGNET_WIRE_WINDING.get();
    }
}
