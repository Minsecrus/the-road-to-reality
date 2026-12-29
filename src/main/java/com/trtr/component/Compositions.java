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
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, INGOT_MOL);
        }
        if (stack.is(Items.CHARCOAL)) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL);
        }
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofMetalItem(stack);
        if (shape != null) {
            return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, shape.metalMol());
        }
        return Mixture.empty(Heat.AMBIENT_K);
    }

    public static ItemStack with(ItemLike item, Mixture mixture) {
        ItemStack stack = new ItemStack(item);
        stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(mixture));
        return stack;
    }

    public static int workHardening(ItemStack stack) {
        return stack.getOrDefault(TRTRComponents.WORK_HARDENING.get(), 0);
    }

    private Compositions() {}
}
