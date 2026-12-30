package com.trtr.rockbreak;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 凿石（docs/019 一、石材）：一把凿子（标签 trtr:chisels，软石也可用铜凿）加若干石料，凿子留在格子里掉一点耐久。
 * 无序。石坯按岩石分软硬，凿子不够硬就凿不成（{@link StoneGrade}）。
 */
public class ChiselRecipe implements CraftingRecipe {
    private final Ingredient stone;
    private final int count;
    private final ItemStack result;

    public ChiselRecipe(Ingredient stone, int count, ItemStack result) {
        this.stone = stone;
        this.count = count;
        this.result = result;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        ItemStack chisel = ItemStack.EMPTY;
        StoneGrade hardest = StoneGrade.SOFT;
        int chisels = 0;
        int stones = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (StoneGrade.isChisel(stack)) {
                chisel = stack;
                chisels++;
            } else if (stone.test(stack)) {
                stones++;
                if (StoneGrade.of(stack).compareTo(hardest) > 0) hardest = StoneGrade.of(stack);
            } else {
                return false;
            }
        }
        return chisels == 1 && stones == count && hardest.cutBy(chisel);
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return result.copy();
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < remaining.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (StoneGrade.isChisel(stack)) {
                ItemStack chisel = stack.copyWithCount(1);
                if (chisel.isDamageableItem()) {
                    chisel.setDamageValue(chisel.getDamageValue() + 1);
                    if (chisel.getDamageValue() >= chisel.getMaxDamage()) continue;
                }
                remaining.set(slot, chisel);
            } else if (stack.hasCraftingRemainingItem()) {
                remaining.set(slot, stack.getCraftingRemainingItem());
            }
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= count + 1;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return RockBreakModule.CHISELLING.get();
    }

    public static class Serializer implements RecipeSerializer<ChiselRecipe> {
        public static final MapCodec<ChiselRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("stone").forGetter(recipe -> recipe.stone),
                Codec.intRange(1, 8).optionalFieldOf("count", 1).forGetter(recipe -> recipe.count),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result)
        ).apply(instance, ChiselRecipe::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChiselRecipe> STREAM_CODEC = StreamCodec.composite(
                Ingredient.CONTENTS_STREAM_CODEC, recipe -> recipe.stone,
                ByteBufCodecs.VAR_INT, recipe -> recipe.count,
                ItemStack.STREAM_CODEC, recipe -> recipe.result,
                ChiselRecipe::new);

        @Override
        public MapCodec<ChiselRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, ChiselRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
