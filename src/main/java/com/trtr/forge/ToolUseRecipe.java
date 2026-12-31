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
 * 锯和锉的用途（docs/013 熟铁工具）：工具留在合成格里，只磨损。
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
            return Workpieces.isIronTool(stack) && !stack.is(ToolKind.FILE.tool()) && !stack.is(ToolKind.CROSSBOW.tool()) && stack.getDamageValue() > 0;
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

    /**
     * 拆：锤子把锻件从柄上敲下来，旧甲敲散成甲片，回炉重锻（docs/047）。磨掉的寿命和附魔跟着锻件走；绳、皮、木柄不要了。
     */
    public static final class Dismantling extends ToolUseRecipe {
        public Dismantling(CraftingBookCategory category) {
            super(category);
        }

        @Override protected boolean isTool(ItemStack stack) { return ForgeAnvilBlock.isHammer(stack); }

        /** 拆出来是什么；拆不得返回空。 */
        private static ItemStack part(ItemStack worn) {
            ToolKind kind = ToolKind.ofTool(worn);
            return kind != null ? new ItemStack(kind.head()) : com.trtr.arms.SuitItem.parts(worn);
        }

        @Override protected boolean isWork(ItemStack stack) { return stack.getDamageValue() > 0 && !part(stack).isEmpty(); }
        @Override protected int wear() { return 1; }

        /** 磨损的锤子既是工具也能是活计：两把锤子放一起，拆的是磨损的那把，所以先认活计。 */
        @Override
        protected ItemStack[] parts(CraftingInput input) {
            ItemStack hammer = ItemStack.EMPTY, worn = ItemStack.EMPTY;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (isWork(stack) && worn.isEmpty() && !(isTool(stack) && hammer.isEmpty())) worn = stack;
                else if (isTool(stack) && hammer.isEmpty()) hammer = stack;
                else return null;
            }
            return hammer.isEmpty() || worn.isEmpty() ? null : new ItemStack[] {hammer, worn};
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack[] parts = parts(input);
            if (parts == null) return ItemStack.EMPTY;
            ItemStack worn = parts[1], loose = part(worn);
            Workpieces.setComposition(loose, com.trtr.component.Compositions.of(worn).scaled(1.0 / loose.getCount()));
            for (var type : new net.minecraft.core.component.DataComponentType<?>[] {ForgeComponents.CARBON.get(), ForgeComponents.SLAG.get(), ForgeComponents.TREATMENT.get(),
                    com.trtr.TRTRComponents.WORK_HARDENING.get(), net.minecraft.core.component.DataComponents.ENCHANTMENTS}) Workpieces.copy(worn, loose, type);
            loose.set(ForgeComponents.WEAR.get(), (float) worn.getDamageValue() / worn.getMaxDamage());
            return loose;
        }

        @Override public RecipeSerializer<?> getSerializer() { return ForgeModule.DISMANTLING.get(); }
    }
}
