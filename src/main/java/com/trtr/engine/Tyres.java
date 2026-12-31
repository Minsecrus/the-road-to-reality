package com.trtr.engine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 轮胎：车上装哪一种由物品定，数值登记在这里。橡胶由做它的模块登记进来，车不用改。
 */
public final class Tyres {
    /**
     * @param topSpeed   这种胎跑得到的车速，m/s：实心的颠散了架，充气的才跑得快
     * @param rolling    滚动阻力的倍数
     * @param lifeMetres 磨穿以前走多远，m
     * @param heavyWear  满载时磨损的倍数。天然胶生热少、跑不热，取 1；丁苯胶载重下生热、掉块，大于 1——
     *                   这正是载货汽车和拖拉机至今多用天然胶的原因
     */
    public record Tyre(double topSpeed, double rolling, double lifeMetres, double heavyWear) {
        public Tyre(double topSpeed, double rolling, double lifeMetres) {
            this(topSpeed, rolling, lifeMetres, 1);
        }
    }

    private static final Map<Supplier<? extends Item>, Tyre> KINDS = new LinkedHashMap<>();
    /** 没有胎，铁轮辋直接压在路上：1896 年的头一辆载货汽车就是这样，每小时十来公里。 */
    public static final Tyre RIMS = new Tyre(3.5, 1.5, Double.POSITIVE_INFINITY);
    /** 皮条夹麻绳绷在轮辋上，跑起来当实心胎看：一战时的实心胶胎限速二十五公里。寿命按游戏取。 */
    static final Tyre LEATHER = new Tyre(7, 1.1, 8_000);

    /** 扩展点：登记一种轮胎。 */
    public static void register(Supplier<? extends Item> item, Tyre tyre) {
        KINDS.put(item, tyre);
    }

    /** 不是轮胎返回 null。 */
    public static Tyre of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        for (var entry : KINDS.entrySet()) if (stack.is(entry.getKey().get())) return entry.getValue();
        return null;
    }

    private Tyres() {}
}
