package com.trtr.vacuum;

import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.component.Compositions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 压制条、烧结条、细丝：名字里带上是钨、敷钍钨还是钼。 */
public class MetalStockItem extends Item {
    public MetalStockItem(Properties properties) {
        super(properties);
    }

    /** tungsten、thoriated 或 molybdenum；没有成分的是空串。 */
    static String metal(ItemStack stack) {
        Mixture metal = Compositions.of(stack);
        if (metal.isEmpty()) return "";
        if (metal.amountOf(RareMetals.MOLYBDENUM) > 0.5 * metal.totalMoles()) return "molybdenum";
        return metal.contains(VacuumChemistry.THORIUM_DIOXIDE) ? "thoriated" : "tungsten";
    }

    @Override
    public Component getName(ItemStack stack) {
        String metal = metal(stack);
        return metal.isEmpty() ? super.getName(stack) : Component.translatable(BuiltInRegistries.ITEM.getKey(this).toLanguageKey("item") + "." + metal);
    }
}
