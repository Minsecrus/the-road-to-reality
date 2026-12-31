package com.trtr.vacuum;

import java.util.stream.Stream;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

/** 合成原料 trtr:soft_glass_seal_wire：膨胀和钠钙、铅玻璃合得来的封接丝。灯泡用这种玻璃吹。 */
public enum SoftSeal implements ICustomIngredient {
    INSTANCE;

    @Override
    public boolean test(ItemStack stack) {
        SealWire wire = stack.get(VacuumModule.SEAL.get());
        return stack.is(VacuumModule.SEAL_WIRE.get()) && wire != null && wire.fitsSoftGlass();
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(SealWireRecipe.made(new SealWire("platinum", ValveRules.PLATINUM_EXPANSION)).copyWithCount(1));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return VacuumModule.SOFT_SEAL.get();
    }
}
