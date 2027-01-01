package com.trtr.crafting;

import com.trtr.TRTRComponents;
import com.trtr.component.Compositions;
import com.trtr.knowledge.PyrometricConeItem;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.process.KilnRules;
import com.trtr.process.KilnTrial;
import net.minecraft.world.item.ItemStack;

/** 陶窑里的物品怎么变：{@link KilnRecipes} 的规则，交给实烧和试算共用的步进（{@link KilnTrial}）。 */
public final class KilnWares implements KilnTrial.Wares<ItemStack> {
    public static final KilnWares RULES = new KilnWares();

    @Override
    public ItemStack fired(ItemStack ware, double temperatureK, boolean smothered) {
        return smothered ? KilnRecipes.smotheredResult(ware, temperatureK) : KilnRecipes.result(ware, temperatureK);
    }

    @Override
    public int soakSeconds(ItemStack ware) {
        return KilnHearthBlockEntity.soakSeconds(ware);
    }

    /** 测温锥只是跟着窑走，没有"烧成"；硅砖、镁砖这类要大窑的坯，陶窑当它到头了，这里还不算。 */
    @Override
    public boolean finished(ItemStack ware, boolean smothered) {
        if (ware.isEmpty() || ware.getItem() instanceof PyrometricConeItem) return true;
        if (!done(ware, smothered)) return false;
        ItemStack hotter = KilnRecipes.result(ware, KilnTrial.HOTTEST_K);
        return hotter == null || ItemStack.isSameItem(ware, hotter);
    }

    /** 此刻这座窑里算不算烧成。闷着烧的窑里，等着还原的矿还不算。 */
    public static boolean done(ItemStack ware, boolean smothered) {
        return KilnRecipes.finished(ware) && !(smothered && KilnRecipes.smotheredResult(ware, KilnRules.FINE_CLAY_SHOCK_K) != null);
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
