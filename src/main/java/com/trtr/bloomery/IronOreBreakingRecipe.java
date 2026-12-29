package com.trtr.bloomery;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.BloomeryRules;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 把整块铁矿敲成炉料（docs/013 竖炉：每层 1 炭 + 1 矿）。合成格里只放一块成分是铁矿、相当于两份以上标准炉料的
 * 东西（地质模块的矿块、粗铁、焙烧过的整块矿），得到同一种物品的若干小块，每块带原成分的若干分之一：
 * 不多一分也不少一分。竖炉只收小块。
 */
public class IronOreBreakingRecipe extends CustomRecipe {
    public IronOreBreakingRecipe(CraftingBookCategory category) {
        super(category);
    }

    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> LUMPS = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("trtr", "ore_lumps"));

    /** 能敲开的整块矿。 */
    public static boolean breakable(ItemStack stack) {
        // Only mined ore lumps break up. Other iron-bearing things (pyrite cinder, slag, pigment) are not lumps of ore.
        return !stack.isEmpty() && stack.is(LUMPS) && BloomeryRules.tooBig(Compositions.of(stack));
    }

    /** 一块敲成的小块：数量是份数（至多一组），每块的成分是原来的若干分之一。 */
    public static ItemStack pieces(ItemStack lump) {
        Mixture whole = Compositions.of(lump);
        int count = Math.min(lump.getMaxStackSize(), BloomeryRules.portions(whole));
        ItemStack pieces = lump.copyWithCount(count);
        pieces.set(TRTRComponents.COMPOSITION.get(), Composition.of(whole.scaled(1.0 / count)));
        return pieces;
    }

    private static ItemStack lump(CraftingInput input) {
        ItemStack lump = ItemStack.EMPTY;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (!lump.isEmpty() || !breakable(stack)) {
                return ItemStack.EMPTY;
            }
            lump = stack;
        }
        return lump;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !lump(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack lump = lump(input);
        return lump.isEmpty() ? ItemStack.EMPTY : pieces(lump);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 1;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return BloomeryModule.ORE_BREAKING.get();
    }
}
