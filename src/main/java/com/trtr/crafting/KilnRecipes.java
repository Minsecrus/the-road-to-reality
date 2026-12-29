package com.trtr.crafting;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.KilnRules;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 陶窑里物品的转变（docs/012 陶窑表）。结果由 process.KilnRules 的化学求解决定，
 * 这里只把"成分变了""烧到了哪一级"翻译成物品。后续迁移为数据（023 kiln_recipe）。
 */
public final class KilnRecipes {
    private static final double HOTTEST_K = 1500;

    /** 扩展点：模块登记自己的窑内转变。 */
    public interface Rule {
        boolean accepts(ItemStack stack);

        /** 该窑温下保温后的结果；没有变化返回 null。数量与输入相同。 */
        ItemStack result(ItemStack stack, double temperatureK);
    }

    private static final java.util.List<Rule> RULES = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void register(Rule rule) {
        RULES.add(rule);
    }

    /** 该物品能否放进窑。 */
    public static boolean accepts(ItemStack stack) {
        for (Rule rule : RULES) {
            if (rule.accepts(stack)) return true;
        }
        return stack.is(Items.CLAY_BALL) || stack.is(TRTRItems.RAW_CRUCIBLE.get())
                || TRTRItems.CastShape.ofRawMold(stack) != null || isOre(stack)
                || TRTRItems.CastShape.ofHead(stack) != null;
    }

    private static boolean isOre(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    /** 在该窑温下保温后会变成什么；没有变化返回 null。数量与输入相同。 */
    public static ItemStack result(ItemStack stack, double temperatureK) {
        if (stack.isEmpty()) {
            return null;
        }
        for (Rule rule : RULES) {
            if (rule.accepts(stack)) return rule.result(stack, temperatureK);
        }
        KilnRules.CeramicStage stage = KilnRules.ceramicStage(temperatureK);
        if (stack.is(Items.CLAY_BALL)) {
            return stage == KilnRules.CeramicStage.RAW ? null : new ItemStack(Items.BRICK, stack.getCount());
        }
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofRawMold(stack);
        if (shape != null) {
            return stage == KilnRules.CeramicStage.RAW ? null : new ItemStack(shape.mold(), stack.getCount());
        }
        if (stack.is(TRTRItems.RAW_CRUCIBLE.get())) {
            return stage == KilnRules.CeramicStage.STONEWARE ? new ItemStack(TRTRItems.CRUCIBLE.get(), stack.getCount()) : null;
        }
        if (isOre(stack)) {
            Mixture before = Compositions.of(stack);
            Mixture after = KilnRules.fire(before, temperatureK);
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = stack.copy();
            fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
            return fired;
        }
        if (TRTRItems.CastShape.ofHead(stack) != null && Compositions.workHardening(stack) > 0
                && temperatureK >= KilnRules.ANNEAL_K) {
            ItemStack annealed = stack.copy();
            annealed.remove(TRTRComponents.WORK_HARDENING.get());
            return annealed;
        }
        return null;
    }

    /** 已经烧到头、再热也不会变的物品：取出时优先。 */
    public static boolean finished(ItemStack stack) {
        return !stack.isEmpty() && result(stack, HOTTEST_K) == null;
    }

    private KilnRecipes() {}
}
