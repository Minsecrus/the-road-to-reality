package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.process.TradeRules;
import com.trtr.process.TradeRules.Good;

/**
 * 行商的货物表（docs/021 行商货物）。两个来源：数据包
 * {@code data/<命名空间>/trtr/trader_goods/*.json}（重载时整表替换），和别的模块在代码里登记的。
 * 表里只写世上有什么货、从多远来；这一趟带哪些由 {@link Trading#pack} 定。
 */
public final class TraderGoods {
    private static final List<Good> REGISTERED = new CopyOnWriteArrayList<>();
    private static volatile List<Good> fromData = List.of();
    private static volatile List<Good> animals = List.of();

    /** 扩展点：登记一种行商货物。since 是世上从哪个文明等级起有人做它，天然的原料是 0。 */
    public static void register(String item, int since, int count) {
        REGISTERED.add(new Good(item, since, count, TradeRules.FAR, java.util.Map.of()));
    }

    /** animals 里的 item 是实体 id。 */
    static void setData(List<Good> goods, List<Good> livestock) {
        fromData = List.copyOf(goods);
        animals = List.copyOf(livestock);
    }

    /** 行商可能牵来的牲畜（{@link Livestock}）；item 是实体 id。 */
    static List<Good> animals() {
        return animals;
    }

    public static List<Good> all() {
        List<Good> all = new ArrayList<>(fromData);
        all.addAll(REGISTERED);
        return all;
    }

    private TraderGoods() {}
}
