package com.trtr.stockpile;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.integration.ProductTints;
import com.trtr.process.ProductForm;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 一堆料长什么样：粗细看标签，颜色看最上面那一件。颜色在服务端算好随方块实体同步，客户端只拿来染贴图。 */
public final class PileLooks {
    /** 大块、碎粒、粉末各一张灰度贴图。 */
    public enum Form implements StringRepresentable {
        LUMPS, GRAINS, POWDER;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final int PLAIN = 0x8A8378;
    /** 成分的颜色和东西看上去不一样、或没有成分的。 */
    private static final Map<String, Integer> COLOURS = new HashMap<>();

    static {
        put(0x3C3B40, "minecraft:coal", "trtr:washed_coal", "trtr:anthracite");
        put(0x3A3530, "minecraft:charcoal");
        put(0x5A4434, "trtr:lignite");
        put(0x5C5854, "trtr:coal_refuse");
        put(0x7C7F86, "trtr:coke");
        put(0xF2F0E8, "trtr:quicklime", "trtr:slaked_lime", "trtr:agricultural_lime", "trtr:lime_flux", "trtr:salt", "trtr:soda_ash",
                "trtr:gypsum_powder", "trtr:salt_cake", "trtr:borax");
        put(0xD8D0B8, "trtr:hydraulic_lime", "trtr:bone_ash", "trtr:saltpeter", "trtr:barilla");
        put(0xB9B5AC, "trtr:wood_ash", "trtr:potash", "trtr:cement_raw_mix");
        put(0xE3D9A6, "minecraft:sand", "trtr:molding_sand");
        put(0xF0ECE0, "trtr:quartz_sand");
        put(0xBE6A2C, "minecraft:red_sand");
        put(0x8B8583, "minecraft:gravel");
        put(0xE8D44A, "trtr:sulfur");
        put(0x3E3C40, "trtr:black_ash");
        put(0xC8A78E, "minecraft:raw_iron");
        put(0xC8704C, "minecraft:raw_copper");
        put(0xE0B040, "minecraft:raw_gold");
        put(0x3FA777, "trtr:malachite_chunk");
        put(0x7A6B52, "trtr:nitre_dirt");
        put(0x6E6E72, "trtr:blast_furnace_slag", "trtr:ground_slag");
    }

    private static void put(int colour, String... items) {
        for (String item : items) COLOURS.put(item, colour);
    }

    public static Form form(ItemStack stack) {
        return stack.is(StockpileModule.POWDER) ? Form.POWDER : stack.is(StockpileModule.GRAINS) ? Form.GRAINS : Form.LUMPS;
    }

    public static int colour(ItemStack stack) {
        Item item = stack.getItem();
        Integer known = COLOURS.get(BuiltInRegistries.ITEM.getKey(item).toString());
        if (known != null) return known;
        for (var tint : ProductTints.all().entrySet()) {
            if (tint.getKey().get() == item) return tint.getValue().applyAsInt(stack);
        }
        Mixture made = Compositions.of(stack);
        if (!made.isEmpty()) return ProductForm.tintOfLoose(made);
        if (item instanceof BlockItem block) return block.getBlock().defaultMapColor().col;
        return PLAIN;
    }

    private PileLooks() {}
}
