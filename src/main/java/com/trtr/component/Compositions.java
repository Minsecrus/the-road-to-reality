package com.trtr.component;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Ores;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** 物品 ↔ 成分。没有成分组件的原版物品按约定的默认成分处理（docs/012 计量约定）。 */
public final class Compositions {
    public static final double INGOT_MOL = 10;
    /**
     * 没有记录的铜锭（战利品箱、行商、从前存档里坩埚浇的）：木炭炼出来的火法铜，含铁百分之一上下（docs/017）。
     * 拉线、回炉、化验、定价都按它，全模组只有这一种说法；要纯铜得电解，或者吹干净了再浇。
     */
    private static final double PLAIN_COPPER_IRON_MOL = 0.1;

    private static final java.util.List<java.util.function.Function<ItemStack, Mixture>> DEFAULTS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块为不带成分组件的物品给出默认成分（返回 null 表示不管）。 */
    public static void registerDefault(java.util.function.Function<ItemStack, Mixture> rule) {
        DEFAULTS.add(rule);
    }

    /** 一件物品的成分；不带成分的物品返回空混合物。 */
    public static Mixture of(ItemStack stack) {
        Composition composition = stack.get(TRTRComponents.COMPOSITION.get());
        if (composition != null) {
            return composition.toMixture();
        }
        for (var rule : DEFAULTS) {
            Mixture mixture = rule.apply(stack);
            if (mixture != null) return mixture;
        }
        if (stack.is(Items.RAW_COPPER)) {
            return Ores.chalcocite();
        }
        if (stack.is(TRTRItems.MALACHITE_CHUNK.get())) {
            return Ores.malachite(Ores.Grade.MEDIUM);
        }
        if (stack.is(Items.COPPER_INGOT)) {
            return plainCopper(INGOT_MOL);
        }
        if (stack.is(Items.COPPER_BLOCK) || stack.is(Items.WAXED_COPPER_BLOCK)) {
            return plainCopper(9 * INGOT_MOL);
        }
        if (stack.is(Items.CHARCOAL)) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL);
        }
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofMetalItem(stack);
        if (shape != null) {
            return plainCopper(shape.metalMol());
        }
        return Mixture.empty(Heat.AMBIENT_K);
    }

    /** 这么多没有记录的铜。 */
    public static Mixture plainCopper(double mol) {
        double iron = PLAIN_COPPER_IRON_MOL * mol / INGOT_MOL;
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, mol - iron).plus(TRTRSubstances.IRON, iron);
    }

    public static ItemStack with(ItemLike item, Mixture mixture) {
        ItemStack stack = new ItemStack(item);
        stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(mixture));
        return stack;
    }

    /** 浇成锭。成分和这种锭没有记录时一模一样的就不写，好和旧存档里、战利品箱里的叠在一起；别的都记着，一点不抹。 */
    public static ItemStack ingot(ItemLike item, Mixture poured) {
        ItemStack plain = new ItemStack(item);
        Composition made = Composition.of(poured);
        return made.equals(Composition.of(of(plain))) ? plain : with(item, poured);
    }

    public static int workHardening(ItemStack stack) {
        return stack.getOrDefault(TRTRComponents.WORK_HARDENING.get(), 0);
    }

    private Compositions() {}
}
