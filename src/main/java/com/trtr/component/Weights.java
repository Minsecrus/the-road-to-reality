package com.trtr.component;

import com.trtr.chem.Mixture;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import net.minecraft.world.item.ItemStack;

/**
 * 东西有多重（docs/057）。矿车、汽车、驳船、索道、桥和吊车都问这里，同一件货换一辆车还是一样重。
 * 有成分的照成分算；没有成分的（木板、羊毛、机器）由各模块登记。
 */
public final class Weights {
    /** 没人登记过的东西按这个算：一格货在矿车里一向约 74 kg，合每件 1.16 kg。 */
    public static final double UNKNOWN_KG = 1.16;

    private static final List<Function<ItemStack, Double>> RULES = new CopyOnWriteArrayList<>();

    /** 扩展点：给不带成分的物品报每件多少千克；不归自己管的返回 null。 */
    public static void register(Function<ItemStack, Double> kgEach) {
        RULES.add(kgEach);
    }

    /** 一件多少千克。 */
    public static double kgEach(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        for (var rule : RULES) {
            Double kg = rule.apply(stack);
            if (kg != null) return kg;
        }
        Mixture made = Compositions.of(stack);
        return made.isEmpty() ? UNKNOWN_KG : made.totalMass() / 1000;
    }

    /** 这一叠多少千克。 */
    public static double kg(ItemStack stack) {
        return kgEach(stack) * stack.getCount();
    }

    /** 一只货舱、一个背包里全部的货，千克。 */
    public static double kg(net.minecraft.world.Container hold) {
        double kg = 0;
        for (int slot = 0; slot < hold.getContainerSize(); slot++) kg += kg(hold.getItem(slot));
        return kg;
    }

    private Weights() {}
}
