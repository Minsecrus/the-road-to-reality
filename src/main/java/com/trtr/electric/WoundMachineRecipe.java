package com.trtr.electric;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * 发电机、电动机的有序合成：配方里的瓷瓶导线就是绕组，它们的金属记在成品上（docs/017 电阻率）。
 * 配方里已经有一台同样的机器时是重绕：机器的别的组件照旧，只换绕组。
 */
public class WoundMachineRecipe extends ShapedRecipe {
    private final ItemStack output;

    public WoundMachineRecipe(CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack output) {
        super("", category, pattern, output);
        this.output = output;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack machine = super.assemble(input, registries);
        Mixture winding = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : input.items()) {
            if (stack.is(ElectricModule.OVERHEAD_WIRE.asItem())) {
                for (var part : Compositions.of(stack).asMap().entrySet()) winding = winding.plus(part.getKey(), part.getValue());
            } else if (stack.is(output.getItem())) {
                machine = stack.copyWithCount(1);
            }
        }
        if (!winding.isEmpty()) machine.set(ElectricModule.WINDING.get(), Composition.of(winding));
        return machine;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ElectricModule.WOUND_MACHINE.get();
    }

    public static class Serializer implements RecipeSerializer<WoundMachineRecipe> {
        private static final MapCodec<WoundMachineRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output)
        ).apply(instance, WoundMachineRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.output);
                },
                buffer -> new WoundMachineRecipe(buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer)));

        @Override public MapCodec<WoundMachineRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, WoundMachineRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
