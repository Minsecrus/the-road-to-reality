package com.trtr.vacuum;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.component.Composition;
import com.trtr.TRTRComponents;
import com.trtr.electric.ElectricModule;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;

/**
 * 无序合成 trtr:portioned：{@link Holds} 的料只用掉写明的那么多，剩的退回格子里；拉丝板、压模这类工具留下。
 * carry 为真时成品带着取走那一份的成分（掺了氧化钍的钨条）。
 */
public class PortionRecipe extends ShapelessRecipe {
    private final ItemStack result;
    private final boolean carry;

    public PortionRecipe(ItemStack result, NonNullList<Ingredient> ingredients, boolean carry) {
        super("", CraftingBookCategory.MISC, result, ingredients);
        this.result = result;
        this.carry = carry;
    }

    /** 这格的料是按份取的，返回它对应的规则。 */
    private Holds rule(ItemStack stack) {
        for (Ingredient ingredient : getIngredients()) {
            if (ingredient.getCustomIngredient() instanceof Holds holds && holds.test(stack)) return holds;
        }
        return null;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack made = result.copy();
        for (ItemStack stack : carry ? input.items() : List.<ItemStack>of()) {
            Holds holds = stack.isEmpty() ? null : rule(stack);
            if (holds != null) made.set(TRTRComponents.COMPOSITION.get(), Composition.of(holds.taken(stack)));
        }
        return made;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = super.getRemainingItems(input);
        for (int i = 0; i < remaining.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.is(ElectricModule.DRAW_PLATE.get()) || stack.is(VacuumModule.PRESSING_MOLD.get())) {
                remaining.set(i, stack.copyWithCount(1));
            } else if (!stack.isEmpty()) {
                Holds holds = rule(stack);
                if (holds != null) remaining.set(i, holds.left(stack));
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return VacuumModule.PORTIONED.get();
    }

    public static final class Serializer implements RecipeSerializer<PortionRecipe> {
        private static final MapCodec<PortionRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
                Ingredient.CODEC_NONEMPTY.listOf(1, 9).xmap(list -> NonNullList.of(Ingredient.EMPTY, list.toArray(Ingredient[]::new)), List::copyOf)
                        .fieldOf("ingredients").forGetter(PortionRecipe::getIngredients),
                Codec.BOOL.optionalFieldOf("carry", false).forGetter(recipe -> recipe.carry)).apply(instance, PortionRecipe::new));
        private static final StreamCodec<RegistryFriendlyByteBuf, PortionRecipe> STREAM_CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, recipe -> recipe.result,
                Ingredient.CONTENTS_STREAM_CODEC.apply(ByteBufCodecs.collection(NonNullList::createWithCapacity)), PortionRecipe::getIngredients,
                ByteBufCodecs.BOOL, recipe -> recipe.carry, PortionRecipe::new);

        @Override
        public MapCodec<PortionRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, PortionRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
