package com.trtr.electric;

import com.trtr.TRTRRecipes;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 干电池（Leclanché 1866 的湿电池，Gassner 1886 年把它调成糊封进锌筒）：锌筒是负极，也是外壳；碳棒周围裹着二氧化锰，
 * 糊里是氯化铵。装在机器里用，用到锌筒蚀穿为止，不能再充。
 *
 * <pre>Zn + 2 MnO2 + 2 NH4Cl → Zn(NH3)2Cl2 + 2 MnO(OH)</pre>
 *
 * 大小按 1890 年代电话、电铃上用的大号干电池。电量由反应算出：每节走 1.5 mol 电子，带负载时约 1.2 V。
 */
public final class DryCells {
    public static final double ELECTRON_MOL = 1.5;
    public static final double LOAD_VOLTS = 1.2;
    public static final double JOULES = ELECTRON_MOL * 96485 * LOAD_VOLTS;
    /** 物品耐久条的格数：一格是千分之一的电。 */
    public static final int STEPS = 1000;

    /** 锌筒比反应掉的厚得多：先蚀穿的只是一处。 */
    static final double CAN_ZINC_MOL = 2.5;
    static final double USED_ZINC_MOL = ELECTRON_MOL / 2;
    static final double DIOXIDE_MOL = ELECTRON_MOL;
    static final double CHLORIDE_MOL = ELECTRON_MOL;

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Making>> MAKING =
            TRTRRecipes.SERIALIZERS.register("dry_cell_making", () -> new SimpleCraftingRecipeSerializer<>(Making::new));

    /** 从装在机器里的电池取电：返回真的取到的。取空了那格换成废电池。 */
    public static double draw(Holder holder, double joules) {
        ItemStack cell = holder.cell();
        if (!cell.is(ElectricModule.DRY_CELL.get())) return 0;
        double owed = holder.owed() + joules;
        int steps = (int) (owed * STEPS / JOULES);
        holder.setOwed(owed - steps * JOULES / STEPS);
        if (steps > 0) {
            int used = cell.getDamageValue() + steps;
            holder.setCell(used >= STEPS ? spent() : damaged(cell, used));
        }
        return joules;
    }

    private static ItemStack damaged(ItemStack cell, int used) {
        ItemStack worn = cell.copy();
        worn.setDamageValue(used);
        return worn;
    }

    /** 剩下的电，百分之几。 */
    public static int percent(ItemStack cell) {
        return cell.is(ElectricModule.DRY_CELL.get()) ? (int) Math.ceil(100.0 * (STEPS - cell.getDamageValue()) / STEPS) : 0;
    }

    /** 废电池：只记还能收回的锌，没蚀掉的锌筒和变成氧化物的那部分；下行蒸馏罐里能蒸出来。 */
    public static ItemStack spent() {
        return Compositions.with(ElectricModule.SPENT_DRY_CELL.get(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.byId("zinc"), CAN_ZINC_MOL - USED_ZINC_MOL)
                .plus(TRTRSubstances.byId("zinc_oxide"), USED_ZINC_MOL));
    }

    /** 装着一节干电池的东西。owed 是用掉了、还没凑够一格的电。 */
    public interface Holder {
        ItemStack cell();

        void setCell(ItemStack cell);

        double owed();

        void setOwed(double joules);
    }

    /** 一锭锌、一块含二氧化锰的矿、氯化铵、一份炭：每样够几节就做几节，至多四节。 */
    public static class Making extends CustomRecipe {
        public Making(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack result(CraftingInput input) {
            int zinc = 0, carbon = 0;
            double dioxide = 0, chloride = 0;
            Substance salt = TRTRSubstances.byId("ammonium_chloride");
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                Mixture mixture = Compositions.of(stack);
                if (stack.is(com.trtr.leadsilver.LeadSilverModule.ZINC_INGOT.get())) {
                    zinc++;
                } else if (stack.is(CARBON)) {
                    carbon++;
                } else if (mixture.amountOf(salt) > 0.9 * mixture.totalMoles()) {
                    chloride += mixture.amountOf(salt);
                } else if (mixture.amountOf(ElectricSubstances.PYROLUSITE) >= DIOXIDE_MOL) {
                    dioxide += mixture.amountOf(ElectricSubstances.PYROLUSITE);
                } else {
                    return ItemStack.EMPTY;
                }
            }
            if (zinc != 1 || carbon != 1) return ItemStack.EMPTY;
            int count = (int) Math.floor(Math.min(Math.min(dioxide / DIOXIDE_MOL, chloride / CHLORIDE_MOL), Compositions.INGOT_MOL / CAN_ZINC_MOL) + 1e-6);
            return count <= 0 ? ItemStack.EMPTY : new ItemStack(ElectricModule.DRY_CELL.get(), count);
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !result(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return result(input);
        }

        @Override
        public boolean canCraftInDimensions(int width, int height) {
            return width * height >= 4;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return MAKING.get();
        }
    }

    private static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> CARBON = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("trtr", "materials/carbon_filler"));

    static void bootstrap() {}

    private DryCells() {}
}
