package com.trtr.power;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.ToDoubleFunction;

import com.trtr.TRTR;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 一件零件装上去松多少。零件自己带着尺寸的，由带尺寸的那一边用 {@link #register} 登记怎么读；还没有尺寸的，
 * 按车它的机床能做到的精度（标签 {@code trtr:precision/1..4}）估一个。
 */
public final class Fits {
    /** 精度一到四档的机床车出来的孔，和轴差多少毫米：脚踏车床二三十丝，磨床一两丝。没有档位的是手锉出来的。 */
    private static final double[] SLACK_MM = {0.3, 0.25, 0.12, 0.05, 0.015};
    private static final List<TagKey<Item>> GRADES = java.util.stream.IntStream.rangeClosed(1, 4).mapToObj(grade ->
            TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "precision/" + grade))).toList();
    private static final List<ToDoubleFunction<ItemStack>> RULES = new CopyOnWriteArrayList<>();

    /** 扩展点：从零件上的尺寸算出间隙，毫米；不认得的返回 NaN。 */
    public static void register(ToDoubleFunction<ItemStack> rule) {
        RULES.add(rule);
    }

    /** 装上去的间隙，毫米。 */
    public static double slackMm(ItemStack part) {
        for (var rule : RULES) {
            double slack = rule.applyAsDouble(part);
            if (!Double.isNaN(slack)) return Math.max(0, slack);
        }
        for (int grade = GRADES.size(); grade > 0; grade--) {
            if (part.is(GRADES.get(grade - 1))) return SLACK_MM[grade];
        }
        return SLACK_MM[0];
    }

    private Fits() {}
}
