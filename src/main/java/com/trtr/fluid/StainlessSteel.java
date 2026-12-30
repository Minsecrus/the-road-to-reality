package com.trtr.fluid;

import java.util.stream.Stream;

import com.mojang.serialization.MapCodec;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 合成原料 trtr:stainless_steel：整锭的合金钢锭、钢条或钢板，成分里 Cr ≥ 13%（docs/017 不锈）。 */
public enum StainlessSteel implements ICustomIngredient {
    INSTANCE;

    public static final DeferredHolder<IngredientType<?>, IngredientType<StainlessSteel>> TYPE =
            WaterPails.TYPES.register("stainless_steel", () -> new IngredientType<>(MapCodec.unit(INSTANCE)));

    /** 触发加载，让上面的类型赶在登记事件之前进登记器。 */
    static void init() {}

    /** 一锭 18% 铬的钢。 */
    public static ItemStack ingot() {
        double metal = Compositions.INGOT_MOL;
        return Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(),
                Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, metal * 0.82).plus(SynthesisSubstances.CHROMIUM, metal * 0.18));
    }

    @Override
    public boolean test(ItemStack stack) {
        if (!stack.is(SynthesisModule.ALLOY_STEEL_INGOT.get()) && !Workpieces.isStock(stack)) return false;
        Mixture steel = Compositions.of(stack);
        return steel.totalMoles() >= Compositions.INGOT_MOL - 0.01 && AlloySteel.isStainless(steel);
    }

    @Override
    public Stream<ItemStack> getItems() {
        return Stream.of(ingot());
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
