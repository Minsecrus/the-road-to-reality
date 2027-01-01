package com.trtr.crafting;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRRecipes;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/**
 * 锭、块、粒之间改个样子（数据 {@code trtr:recast}，写法同无序合成）：九块不同炉次的铜码成一块，成分是九块的平均；
 * 拆开还是这个成分。总量一点不变，含铁的铜不会拆出纯铜来。
 */
public class RecastRecipe extends ShapelessRecipe {
    private final ItemStack output;

    public RecastRecipe(String group, CraftingBookCategory category, ItemStack output, NonNullList<Ingredient> ingredients) {
        super(group, category, output, ingredients);
        this.output = output;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        Mixture metal = Mixture.empty(Heat.AMBIENT_K);
        for (ItemStack stack : input.items()) metal = metal.plusAll(Compositions.of(stack));
        ItemStack made = super.assemble(input, registries);
        return metal.isEmpty() ? made : Compositions.ingot(made.getItem(), metal.scaled(1.0 / made.getCount())).copyWithCount(made.getCount());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TRTRRecipes.RECAST.get();
    }

    public static class Serializer implements RecipeSerializer<RecastRecipe> {
        private static final MapCodec<RecastRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                com.mojang.serialization.Codec.STRING.optionalFieldOf("group", "").forGetter(ShapelessRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapelessRecipe::category),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
                Ingredient.CODEC_NONEMPTY.listOf(1, 9).fieldOf("ingredients").xmap(
                        list -> NonNullList.of(Ingredient.EMPTY, list.toArray(Ingredient[]::new)), list -> list).forGetter(ShapelessRecipe::getIngredients)
        ).apply(instance, RecastRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, RecastRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> RecipeSerializer.SHAPELESS_RECIPE.streamCodec().encode(buffer,
                        new ShapelessRecipe(recipe.getGroup(), recipe.category(), recipe.output, recipe.getIngredients())),
                buffer -> {
                    ShapelessRecipe plain = RecipeSerializer.SHAPELESS_RECIPE.streamCodec().decode(buffer);
                    return new RecastRecipe(plain.getGroup(), plain.category(), plain.getResultItem(null), plain.getIngredients());
                });

        @Override
        public MapCodec<RecastRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, RecastRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
