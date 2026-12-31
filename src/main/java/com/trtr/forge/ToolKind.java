package com.trtr.forge;

import java.util.function.Function;

import com.trtr.TRTRItems;
import com.trtr.process.Forging.Product;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 铁工具（docs/013 熟铁工具、017 工具系数）：工具头由锻打得到，配绳和木棍组装。
 * 同一件物品既是熟铁工具也是钢工具：硬度、耐久、名字都由含碳分布和热处理算出。
 */
public enum ToolKind {
    PICKAXE(Product.PICKAXE_HEAD, 1.0, "iron_pickaxe", properties -> new PickaxeItem(tier(), properties
            .attributes(DiggerItem.createAttributes(tier(), 1.0F, -2.8F))) {
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    AXE(Product.AXE_HEAD, 1.0, "iron_axe", properties -> new AxeItem(tier(), properties
            .attributes(DiggerItem.createAttributes(tier(), 6.0F, -3.1F))) {
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    SHOVEL(Product.SHOVEL_HEAD, 1.0, "iron_shovel", properties -> new ShovelItem(tier(), properties
            .attributes(DiggerItem.createAttributes(tier(), 1.5F, -3.0F))) {
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    HOE(Product.HOE_HEAD, 0.8, "iron_hoe", properties -> new HoeItem(tier(), properties
            .attributes(DiggerItem.createAttributes(tier(), -2.0F, -1.0F))) {
        @Override public net.minecraft.world.InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
            return com.trtr.arms.WideHoe.till(context, super::useOn);
        }
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    KNIFE(Product.KNIFE_HEAD, 0.8, "iron_knife", properties -> new SwordItem(tier(), properties
            .attributes(SwordItem.createAttributes(tier(), 2, -1.8F))) {
        @Override public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
            return ability == ItemAbilities.AXE_STRIP || super.canPerformAction(stack, ability);
        }
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    SAW(Product.SAW_HEAD, 0.6, "iron_saw", ToolKind::plain),
    FILE(Product.FILE_HEAD, 0.4, "iron_file", ToolKind::plain),
    CHISEL(Product.CHISEL_HEAD, 0.8, "iron_chisel", ToolKind::plain),
    HAMMER(Product.HAMMER_HEAD, 1.0, "forging_hammer", ToolKind::plain),
    /** 兵器（docs/047）。攻击力由 {@link com.trtr.arms.ArmsEvents} 按硬度写上，这里只定攻速和够得着的距离。 */
    SWORD(Product.SWORD_BLADE, 1.0, "iron_sword", properties -> new SwordItem(tier(), properties
            .attributes(SwordItem.createAttributes(tier(), 0, -2.4F))) {
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    SPEAR(Product.SPEAR_HEAD, 0.9, "iron_spear", properties -> new SwordItem(tier(), properties
            .attributes(com.trtr.life.LifeFinal.withReach(SwordItem.createAttributes(tier(), 0, -2.4F), com.trtr.process.ArmsRules.SPEAR_REACH))) {
        /** 矛是捅的，横扫不了。 */
        @Override public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
            return ability != ItemAbilities.SWORD_SWEEP && super.canPerformAction(stack, ability);
        }
        @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }),
    /** 钢弩：弓臂就是锻件，力气看它的硬度。 */
    CROSSBOW(Product.CROSSBOW_PROD, 0.8, "iron_crossbow", com.trtr.arms.SteelCrossbowItem::new);

    private final Product product;
    private final double toolFactor;
    private final DeferredItem<Item> head;
    private final DeferredItem<Item> tool;

    ToolKind(Product product, double toolFactor, String toolId, Function<Item.Properties, Item> factory) {
        this.product = product;
        this.toolFactor = toolFactor;
        this.head = TRTRItems.ITEMS.register("iron_" + key() + "_head", () -> new HotItem(new Item.Properties().stacksTo(1)));
        this.tool = TRTRItems.ITEMS.register(toolId, () -> factory.apply(new Item.Properties()));
    }

    private static Tier tier() {
        return ForgeModule.IRON_TIER;
    }

    /** 锯、锉、凿、锻锤：暂时只有耐久，用途由木工、机械模块接入。 */
    private static Item plain(Item.Properties properties) {
        return new Item(properties.durability(tier().getUses())) {
            @Override public Component getName(ItemStack stack) { return Workpieces.name(stack, getDescriptionId(stack)); }
            @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
            @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
        };
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public Product product() {
        return product;
    }

    /** 耐久系数（docs/017）：镐、斧、锹、剑 1.0；矛 0.9；锄、刀、弩 0.8；锯 0.6；锉 0.4。凿取 0.8，锻锤取 1.0。 */
    public double toolFactor() {
        return toolFactor;
    }

    public Item head() {
        return head.get();
    }

    public Item tool() {
        return tool.get();
    }

    public static ToolKind ofHead(ItemStack stack) {
        for (ToolKind kind : values()) {
            if (stack.is(kind.head())) return kind;
        }
        return null;
    }

    public static ToolKind ofTool(ItemStack stack) {
        for (ToolKind kind : values()) {
            if (stack.is(kind.tool())) return kind;
        }
        return null;
    }

    public static ToolKind ofProduct(Product product) {
        for (ToolKind kind : values()) {
            if (kind.product == product) return kind;
        }
        return null;
    }
}
