package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.crafting.KilnWares;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.LimeShaft;
import com.trtr.process.LimeTrial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 料柱里的物品：石灰岩、泥灰岩和各种炭。怎么烧和架子上的东西问同一份规则（{@link KilnWares}）。 */
public final class LimePieces implements LimeShaft.Pieces<ItemStack> {
    public static final LimePieces RULES = new LimePieces();

    /** 一座窑的试算；问过的都记着，一个界面留一个。 */
    public static LimeTrial<ItemStack> trial() {
        return new LimeTrial<>(RULES, new ItemStack(LimeModule.LIMESTONE_ITEM.get()), new ItemStack(Items.CHARCOAL));
    }

    @Override
    public FurnaceFuel fuel(ItemStack piece) {
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(piece);
        return fuel != null && fuel.wood() ? null : fuel;
    }

    @Override
    public boolean stone(ItemStack piece) {
        return LimeModule.stoneOf(piece) != null;
    }

    @Override
    public ItemStack fired(ItemStack ware, double temperatureK, boolean smothered) {
        return KilnWares.RULES.fired(ware, temperatureK, smothered);
    }

    @Override
    public int soakSeconds(ItemStack ware) {
        return KilnWares.RULES.soakSeconds(ware);
    }

    @Override
    public double heat(ItemStack before, ItemStack after) {
        return KilnWares.RULES.heat(before, after);
    }

    @Override
    public Mixture load(ItemStack ware) {
        return KilnWares.RULES.load(ware);
    }

    @Override
    public boolean finished(ItemStack ware, boolean smothered) {
        return KilnWares.RULES.finished(ware, smothered);
    }

    @Override
    public boolean same(ItemStack a, ItemStack b) {
        return KilnWares.RULES.same(a, b);
    }

    private LimePieces() {}
}
