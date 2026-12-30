package com.trtr.forge;

import com.trtr.power.PowerRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 锯和锉的用途（docs/013 熟铁工具；规格没有写明，数值见 docs/034）：工具留在合成格里，只磨损。
 * 锯：一根原木 → 5 块板（徒手 4 块，水力锯 6 块）。锉：把磨钝的铁、钢工具锉利，补回耐久上限的四分之一。
 */
public abstract class ToolUseRecipe extends CustomRecipe {
    public static final int SAWN_PLANKS = 5;
    public static final int FILE_WEAR = 2;
    public static final double FILED_SHARE = 0.25;

    protected ToolUseRecipe(CraftingBookCategory category) {
        super(category);
    }

    protected abstract boolean isTool(ItemStack stack);

    protected abstract boolean isWork(ItemStack stack);

    protected abstract int wear();

    /** 格子里正好一件工具、一件活计；否则 null。返回 {工具, 活计}。 */
    protected ItemStack[] parts(CraftingInput input) {
        ItemStack tool = ItemStack.EMPTY, work = ItemStack.EMPTY;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (isTool(stack) && tool.isEmpty()) {
                tool = stack;
            } else if (isWork(stack) && work.isEmpty()) {
                work = stack;
            } else {
                return null;
            }
        }
        return tool.isEmpty() || work.isEmpty() ? null : new ItemStack[] {tool, work};
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return parts(input) != null;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (!stack.isEmpty() && isTool(stack) && parts(input) != null && parts(input)[0] == stack) {
                ItemStack worn = stack.copy();
                worn.setDamageValue(worn.getDamageValue() + wear());
                left.set(slot, worn.getDamageValue() >= worn.getMaxDamage() ? ItemStack.EMPTY : worn);
            }
        }
        return left;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 2;
    }

    public static final class Sawing extends ToolUseRecipe {
        public Sawing(CraftingBookCategory category) {
            super(category);
        }

        @Override protected boolean isTool(ItemStack stack) { return stack.is(ToolKind.SAW.tool()); }
        @Override protected boolean isWork(ItemStack stack) { return PowerRecipes.planksOf(stack) != null; }
        @Override protected int wear() { return 1; }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack[] parts = parts(input);
            Item planks = parts == null ? null : PowerRecipes.planksOf(parts[1]);
            return planks == null ? ItemStack.EMPTY : new ItemStack(planks, SAWN_PLANKS);
        }

        @Override public RecipeSerializer<?> getSerializer() { return ForgeModule.SAWING.get(); }
    }

    public static final class Filing extends ToolUseRecipe {
        public Filing(CraftingBookCategory category) {
            super(category);
        }

        @Override protected boolean isTool(ItemStack stack) { return stack.is(ToolKind.FILE.tool()); }

        @Override
        protected boolean isWork(ItemStack stack) {
            return Workpieces.isIronTool(stack) && !stack.is(ToolKind.FILE.tool()) && stack.getDamageValue() > 0;
        }

        @Override protected int wear() { return FILE_WEAR; }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack[] parts = parts(input);
            if (parts == null) return ItemStack.EMPTY;
            ItemStack sharp = parts[1].copyWithCount(1);
            sharp.setDamageValue(Math.max(0, sharp.getDamageValue() - (int) Math.ceil(sharp.getMaxDamage() * FILED_SHARE)));
            return sharp;
        }

        @Override public RecipeSerializer<?> getSerializer() { return ForgeModule.FILING.get(); }
    }
}
