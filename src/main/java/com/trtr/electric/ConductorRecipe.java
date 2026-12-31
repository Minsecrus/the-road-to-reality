package com.trtr.electric;

import com.trtr.TRTRComponents;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.Conductors;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 拉线与打母线（docs/018 电：导线电阻按材料）。金属带着成分进来，导线带着同样的成分出去：
 *
 * <pre>
 * 1 块金属 + 拉丝板 + 瓷瓶  → 8 段瓷瓶导线（拉丝板留下）
 * 3 块同样的金属 + 瓷瓶     → 2 段母线
 * </pre>
 *
 * 金属是任何成分以铜、铝或铁为主的物品（铜锭、粗铜、电解铜、铝、铁）。
 */
public class ConductorRecipe extends CustomRecipe {
    /** 架线用的绝缘子：瓷的，或不再熔化的电木（docs/038）。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.item.Item> INSULATORS =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                    net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "insulators"));
    public static final int WIRES = 8;
    public static final int BUSBARS = 2;
    public static final int BUSBAR_METAL = 3;
    /** 够做导体的金属至少这么多 mol（一锭 10 mol）。 */
    public static final double MIN_METAL_MOL = 5;
    /** 一锭坩埚铜：铜里带质量 1% 的铁。 */
    private static final Mixture CRUCIBLE_COPPER = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 9.886)
            .plus(TRTRSubstances.IRON, 0.114);

    public ConductorRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 这件物品能不能拉成线。 */
    public static boolean isConductorStock(ItemStack stack) {
        if (stack.isEmpty() || stack.is(ElectricModule.OVERHEAD_WIRE.asItem()) || stack.is(ElectricModule.BUSBAR.asItem())) {
            return false;
        }
        Mixture metal = stockMetal(stack);
        if (metal.totalMoles() < MIN_METAL_MOL) return false;
        double conductor = Conductors.massPercent(metal, Element.CU) + Conductors.massPercent(metal, Element.AL)
                + Conductors.massPercent(metal, Element.FE);
        // Ores hold these elements too, but bound to sulfur, oxygen and carbon: a conductor is mostly metal.
        return conductor >= 90;
    }

    /**
     * 拉线时一块料的成分。坩埚浇出的铜锭不记成分（好堆叠），拉成线就按坩埚铜算：含铁 1%（docs/017），相对电阻 7；
     * 电解槽出的锭记着成分。
     */
    public static Mixture stockMetal(ItemStack stack) {
        return stack.is(Items.COPPER_INGOT) && !stack.has(TRTRComponents.COMPOSITION.get()) ? CRUCIBLE_COPPER : Compositions.of(stack);
    }

    private static ItemStack make(net.minecraft.world.level.ItemLike item, int count, Mixture each) {
        ItemStack stack = new ItemStack(item, count);
        stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(each));
        return stack;
    }

    /**
     * 每段导体分到的金属：按比例分，再照成分表的精度（0.001 mol）取整。主金属之外的杂质向下取整，零头归主金属——
     * 四舍五入会把电解铜锭里万分之几的铁在每段线上进成 0.001 mol，拉出的线反而不如锭纯，电解就白做了。
     */
    static Mixture share(Mixture stock, double factor) {
        Mixture scaled = stock.scaled(factor);
        com.trtr.chem.Substance main = null;
        double most = 0;
        for (var entry : scaled.asMap().entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                main = entry.getKey();
            }
        }
        if (main == null) return scaled;
        Mixture each = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        double minor = 0;
        for (var entry : scaled.asMap().entrySet()) {
            if (entry.getKey() == main) continue;
            double kept = Math.floor(entry.getValue() * 1000.0 + 1e-6) / 1000.0;
            if (kept > 0) {
                each = each.plus(entry.getKey(), kept);
                minor += kept;
            }
        }
        return each.plus(main, scaled.totalMoles() - minor);
    }

    /** 一块金属拉出的导线。 */
    public static ItemStack wires(ItemStack stock) {
        return make(ElectricModule.OVERHEAD_WIRE, WIRES, share(stockMetal(stock), 1.0 / WIRES));
    }

    /** 三块金属打出的母线。 */
    public static ItemStack busbars(ItemStack stock) {
        return make(ElectricModule.BUSBAR, BUSBARS, share(stockMetal(stock), (double) BUSBAR_METAL / BUSBARS));
    }

    private static ItemStack result(CraftingInput input) {
        ItemStack stock = ItemStack.EMPTY;
        int metal = 0;
        int plates = 0;
        int insulators = 0;
        for (ItemStack stack : input.items()) {
            if (stack.isEmpty()) continue;
            if (stack.is(ElectricModule.DRAW_PLATE.get())) {
                plates++;
            } else if (stack.is(INSULATORS)) {
                insulators++;
            } else if (isConductorStock(stack) && (stock.isEmpty() || ItemStack.isSameItemSameComponents(stock, stack))) {
                stock = stack;
                metal++;
            } else {
                return ItemStack.EMPTY;
            }
        }
        if (insulators != 1) return ItemStack.EMPTY;
        if (metal == 1 && plates == 1) return wires(stock);
        if (metal == BUSBAR_METAL && plates == 0) return busbars(stock);
        return ItemStack.EMPTY;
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
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int i = 0; i < remaining.size(); i++) {
            if (input.getItem(i).is(ElectricModule.DRAW_PLATE.get())) remaining.set(i, input.getItem(i).copyWithCount(1));
        }
        return remaining;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ElectricModule.CONDUCTOR_DRAWING.get();
    }
}
