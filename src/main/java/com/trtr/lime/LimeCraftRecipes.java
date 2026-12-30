package com.trtr.lime;

import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.GlassRules;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** 要看物品成分、组件的两条合成：透镜装柄成放大镜；软锰矿拣出"玻璃匠的肥皂"。 */
public final class LimeCraftRecipes {
    /** 镜片能用的次数 × 这个数 = 放大镜的耐久。 */
    public static final int USES_PER_WALL_USE = 8;

    /** 退过火的透镜 + 木棍 → 放大镜。耐久随镜片壁厚（偏厚 128、均匀 256、偏薄 64），铅玻璃的镜片另记一笔。 */
    public static final class Magnifier extends CustomRecipe {
        public Magnifier(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack lens(CraftingInput input) {
            ItemStack lens = ItemStack.EMPTY;
            int sticks = 0;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (stack.is(LimeModule.GLASS_LENS.get()) && lens.isEmpty() && !Glassware.unannealed(stack)) {
                    lens = stack;
                } else if (stack.is(Items.STICK)) {
                    sticks++;
                } else {
                    return ItemStack.EMPTY;
                }
            }
            return sticks == 1 ? lens : ItemStack.EMPTY;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !lens(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack lens = lens(input);
            if (lens.isEmpty()) return ItemStack.EMPTY;
            ItemStack magnifier = new ItemStack(LimeModule.MAGNIFIER.get());
            GlassRules.Wall wall = Glassware.wall(lens);
            magnifier.set(DataComponents.MAX_DAMAGE, (wall == null ? GlassRules.Wall.THICK : wall).uses() * USES_PER_WALL_USE);
            Mixture glass = Glassware.glassOf(lens);
            if (glass != null && GlassRules.flint(glass)) {
                magnifier.set(LimeModule.FLINT_LENS.get(), true);
            }
            return magnifier;
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return LimeModule.MAGNIFIER_RECIPE.get();
        }
    }

    /** 一块含软锰矿的矿料单独放进合成格：拣出 MnO2，每 0.5 mol 一份"玻璃匠的肥皂"，脉石不要了。 */
    public static final class Soap extends CustomRecipe {
        public Soap(CraftingBookCategory category) {
            super(category);
        }

        private static int portions(CraftingInput input) {
            ItemStack ore = ItemStack.EMPTY;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (!ore.isEmpty() || stack.is(LimeModule.GLASSMAKERS_SOAP.get())) return 0;
                ore = stack;
            }
            if (ore.isEmpty() || !ore.has(com.trtr.TRTRComponents.COMPOSITION.get())) return 0;
            return (int) Math.min(64, Math.floor(Compositions.of(ore).amountOf(LimeChemistry.PYROLUSITE) / GlassRules.SOAP_MOL + 1e-9));
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return portions(input) > 0;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            int portions = portions(input);
            return portions <= 0 ? ItemStack.EMPTY : new ItemStack(LimeModule.GLASSMAKERS_SOAP.get(), portions);
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 1;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return LimeModule.SOAP_RECIPE.get();
        }
    }

    private LimeCraftRecipes() {}
}
