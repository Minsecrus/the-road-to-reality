package com.trtr.radiation;

import java.util.stream.Stream;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.WaterPails;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 合成原料 trtr:substance：成分里至少有 mol 这种物质、并且占到 share 的固体（晶体、粉、金属块都行）。 */
public record SubstanceIngredient(String substance, double mol, double share) implements ICustomIngredient {
    public static final MapCodec<SubstanceIngredient> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("substance").forGetter(SubstanceIngredient::substance),
            Codec.DOUBLE.fieldOf("mol").forGetter(SubstanceIngredient::mol),
            Codec.DOUBLE.optionalFieldOf("share", 0.9).forGetter(SubstanceIngredient::share)).apply(instance, SubstanceIngredient::new));
    public static final DeferredHolder<IngredientType<?>, IngredientType<SubstanceIngredient>> TYPE =
            WaterPails.TYPES.register("substance", () -> new IngredientType<>(CODEC));

    static void init() {}

    @Override
    public boolean test(ItemStack stack) {
        if (FluidItems.capacity(stack) > 0) return false;
        Substance wanted = TRTRSubstances.byId(substance);
        Mixture mixture = Compositions.of(stack);
        double have = wanted == null ? 0 : mixture.amountOf(wanted);
        return have >= mol - 1e-6 && have >= share * mixture.totalMoles();
    }

    @Override
    public Stream<ItemStack> getItems() {
        Substance wanted = TRTRSubstances.byId(substance);
        return wanted == null ? Stream.empty() : Stream.of(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, wanted, mol)));
    }

    @Override
    public boolean isSimple() {
        return false;
    }

    @Override
    public IngredientType<?> getType() {
        return TYPE.get();
    }
}
