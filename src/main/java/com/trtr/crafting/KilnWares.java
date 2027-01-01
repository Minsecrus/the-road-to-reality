package com.trtr.crafting;

import com.trtr.TRTRComponents;
import com.trtr.component.Compositions;
import com.trtr.knowledge.PyrometricConeItem;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.process.KilnRules;
import com.trtr.process.WareFiring;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 窑里的物品怎么变：{@link KilnRecipes} 的规则，交给实烧和试算共用的步进（{@link WareFiring}）。陶窑和砌筑的大窑都问这一份。 */
public final class KilnWares implements WareFiring.Wares<ItemStack> {
    public static final KilnWares RULES = new KilnWares();

    @Override
    public ItemStack fired(ItemStack ware, double temperatureK, boolean smothered) {
        // Limestone is not wanted in the pottery kiln, and its air is its own: it only needs the heat.
        return smothered && LimeModule.stoneOf(ware) == null ? KilnRecipes.smotheredResult(ware, temperatureK) : KilnHearthBlockEntity.result(ware, temperatureK);
    }

    @Override
    public int soakSeconds(ItemStack ware) {
        return KilnHearthBlockEntity.soakSeconds(ware);
    }

    /** 石灰岩分解、矿石焙烧，按成分算。泥坯脱水在四百多到六百摄氏度就完了，那份热算在升温里（{@link #unfired}）。 */
    @Override
    public double heat(ItemStack before, ItemStack after) {
        com.trtr.chem.Mixture had = Compositions.of(before), left = Compositions.of(after);
        return had.isEmpty() || left.isEmpty() ? 0 : com.trtr.chem.Enthalpies.fired(had, left) * before.getCount();
    }

    @Override
    public com.trtr.chem.Mixture load(ItemStack ware) {
        return com.trtr.component.HeatLoad.of(ware);
    }

    private static final java.util.Map<net.minecraft.world.item.Item, Boolean> UNFIRED = new java.util.concurrent.ConcurrentHashMap<>();

    /** 还没烧过的泥坯：里头有水，升温时比烧好的多吃一份热。 */
    public static boolean unfired(ItemStack stack) {
        return Compositions.of(stack).isEmpty() && UNFIRED.computeIfAbsent(stack.getItem(), item -> {
            ItemStack fired = KilnHearthBlockEntity.result(new ItemStack(item), KilnRules.HOTTEST_CLAY_K);
            return fired != null && !fired.is(item);
        });
    }

    /** 测温锥只是跟着窑走，没有"烧成"；硅砖、镁砖这类要大窑的坯，陶窑当它到头了，这里还不算。 */
    @Override
    public boolean finished(ItemStack ware, boolean smothered) {
        if (ware.isEmpty() || ware.getItem() instanceof PyrometricConeItem) return true;
        if (!done(ware, smothered)) return false;
        ItemStack hotter = KilnHearthBlockEntity.result(ware, WareFiring.HOTTEST_K);
        return hotter == null || ItemStack.isSameItem(ware, hotter);
    }

    /** 没掺砂的细泥砖急冷即裂，别的都经得起（docs/017 抗热震）。 */
    @Override
    public double shockK(ItemStack ware) {
        return ware.is(Items.BRICK) ? KilnRules.FINE_CLAY_SHOCK_K : Double.POSITIVE_INFINITY;
    }

    /** 此刻这座窑里算不算烧成。闷着烧的窑里，等着还原的矿还不算。 */
    public static boolean done(ItemStack ware, boolean smothered) {
        return LimeModule.stoneOf(ware) == null && KilnRecipes.finished(ware) && !(smothered && KilnRecipes.smotheredResult(ware, KilnRules.FINE_CLAY_SHOCK_K) != null);
    }

    /** 分两步焙和一步焙到底的矿，成分差在小数的末尾，仍然是同一样东西。 */
    @Override
    public boolean same(ItemStack a, ItemStack b) {
        if (ItemStack.matches(a, b)) return true;
        if (!a.is(b.getItem()) || a.getCount() != b.getCount() || !a.has(TRTRComponents.COMPOSITION.get()) || !b.has(TRTRComponents.COMPOSITION.get())
                || !KilnRules.sameComposition(Compositions.of(a), Compositions.of(b))) {
            return false;
        }
        ItemStack copy = a.copy();
        copy.set(TRTRComponents.COMPOSITION.get(), b.get(TRTRComponents.COMPOSITION.get()));
        return ItemStack.matches(copy, b);
    }

    private KilnWares() {}
}
