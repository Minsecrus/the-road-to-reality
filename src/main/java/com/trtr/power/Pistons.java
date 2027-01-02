package com.trtr.power;

import com.trtr.TRTR;
import com.trtr.engine.EngineModule;
import com.trtr.process.Packing;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/** 哪样东西塞得进活塞边上的槽里（{@link Packing}）：一张皮，一把麻纤维，一只带铁环的活塞。 */
final class Pistons {
    private static Item hemp() {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "hemp_fiber"));
    }

    /** 不是填料返回 null。 */
    @Nullable
    static Packing of(ItemStack stack) {
        return stack.is(Items.LEATHER) ? Packing.LEATHER : stack.is(EngineModule.PISTON.get()) ? Packing.RINGS : stack.is(hemp()) ? Packing.HEMP : null;
    }

    static ItemStack sample(Packing packing) {
        return new ItemStack(switch (packing) {
            case LEATHER -> Items.LEATHER;
            case HEMP -> hemp();
            case RINGS -> EngineModule.PISTON.get();
        });
    }

    private Pistons() {}
}
