package com.trtr.arms;

import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.CopperAlloy;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 工具、兵器和盔甲的附魔力和修理料（ADR-008）。模组里所有带耐久的东西都问这里，不各写各的。
 * 附魔力随材料长：燧石最钝，硬质合金和芳纶最灵。能附哪些魔看原版的物品标签。
 */
public final class Upkeep {
    private static final int STONE_AGE = 5, COPPER = 7, QUILTED = 8, BRONZE = 9, IRON = 10, STEEL = 12, ALLOY = 14, SPRING = 16, HIGH_SPEED = 18, MODERN = 20;

    public static int enchantability(ItemStack stack) {
        if (ArmsModule.isModern(stack)) return MODERN;
        if (stack.getItem() instanceof SuitItem armour && armour.suit() == com.trtr.process.ArmsRules.Suit.QUILTED) return QUILTED;
        if (Workpieces.isIronTool(stack) || SuitItem.isForged(stack)) {
            AlloySteel.Grade grade = Workpieces.grade(stack);
            if (grade != null) return grade == AlloySteel.Grade.SPRING ? SPRING : grade == AlloySteel.Grade.HIGH_SPEED ? HIGH_SPEED : ALLOY;
            return Workpieces.family(stack) == com.trtr.chem.IronProperties.Family.STEEL ? STEEL : IRON;
        }
        if (TRTRItems.isCopperTool(stack) || SuitItem.isBronze(stack)) return CopperAlloy.isBronze(Compositions.of(stack)) ? BRONZE : COPPER;
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().startsWith("iron_") ? IRON : STONE_AGE;
    }

    /** 铁砧上能不能拿 material 修 stack：同一种材料才行。 */
    public static boolean repairs(ItemStack stack, ItemStack material) {
        if (Workpieces.isIronTool(stack) || SuitItem.isForged(stack)) return sameSteel(stack, material);
        if (TRTRItems.isCopperTool(stack) || SuitItem.isBronze(stack)) {
            return CopperAlloy.isBronze(Compositions.of(stack)) ? material.is(BronzeModule.BRONZE_INGOT.get()) : material.is(Items.COPPER_INGOT);
        }
        if (stack.is(ArmsModule.COMPOUND_CROSSBOW.get())) return sameGrade(AlloySteel.Grade.SPRING, material);
        if (stack.is(ArmsModule.CHAINSAW.get())) return sameGrade(AlloySteel.Grade.HIGH_SPEED, material) || material.is(com.trtr.engine.EngineModule.PISTON.get());
        if (stack.is(ArmsModule.CARBIDE_PICKAXE.get()) || stack.is(ArmsModule.CARBIDE_SWORD.get())) return material.is(ArmsModule.CARBIDE_TIP.get());
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (path.startsWith("flint_")) return material.is(TRTRItems.FLINT.get()) || material.is(TRTRItems.FLINT_BLADE.get());
        if (path.startsWith("bone_")) return material.is(Items.BONE);
        if (path.startsWith("iron_") || path.endsWith("_tongs") && !path.startsWith("wooden_")) return Workpieces.isBar(material) || material.is(Items.IRON_INGOT);
        if (path.startsWith("copper_")) return material.is(Items.COPPER_INGOT);
        if (path.contains("stone")) return material.is(TRTRItems.LOOSE_STONE.get());
        if (path.equals("sieve")) return material.is(TRTRItems.PLANT_FIBER.get());
        return path.startsWith("wooden_") && material.is(ItemTags.PLANKS);
    }

    private static ItemStack stock(ItemStack material) {
        ItemStack bar = Workpieces.stockFrom(material);
        return bar.isEmpty() ? material : bar;
    }

    private static boolean sameGrade(AlloySteel.Grade grade, ItemStack material) {
        ItemStack bar = stock(material);
        return Workpieces.isStock(bar) && Workpieces.grade(bar) == grade;
    }

    /** 熟铁配熟铁，钢配钢，合金钢要同一个牌号。 */
    private static boolean sameSteel(ItemStack stack, ItemStack material) {
        if (material.is(Items.IRON_INGOT)) return Workpieces.family(stack) == com.trtr.chem.IronProperties.Family.WROUGHT_IRON;
        ItemStack bar = stock(material);
        return Workpieces.isStock(bar) && Workpieces.family(bar) == Workpieces.family(stack) && Workpieces.grade(bar) == Workpieces.grade(stack);
    }

    private Upkeep() {}
}
