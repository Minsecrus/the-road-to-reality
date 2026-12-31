package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.process.TradeRules;
import com.trtr.process.TradeRules.Good;

/**
 * 行商的货物表（docs/021 行商货物）。两个来源：数据包
 * {@code data/<命名空间>/trtr/trader_goods/*.json}（重载时整表替换），和别的模块在代码里登记的。
 */
public final class TraderGoods {
    private static final List<Good> REGISTERED = new CopyOnWriteArrayList<>();
    private static volatile List<Good> fromData = List.of();
    private static volatile List<Good> animals = List.of();

    /** 扩展点：登记一种行商货物（原料）。运费系数 ≥ 1，默认用 {@link TradeRules#DEFAULT_FREIGHT}。 */
    public static void register(String item, int minLevel, int count, double freight) {
        REGISTERED.add(new Good(item, minLevel, count, freight));
    }

    /** animals 里的 item 是实体 id。 */
    static void setData(List<Good> goods, List<Good> livestock) {
        fromData = List.copyOf(goods);
        animals = List.copyOf(livestock);
    }

    /** 这个文明等级下行商可能牵来的牲畜（{@link Livestock}）；item 是实体 id。 */
    static List<Good> animals(int civLevel) {
        return TradeRules.stock(animals, civLevel);
    }

    public static List<Good> all() {
        List<Good> all = new ArrayList<>(fromData);
        all.addAll(REGISTERED);
        return all;
    }

    /** 这个文明等级下行商带的货。 */
    public static List<Good> stock(int civLevel) {
        return TradeRules.stock(all(), civLevel);
    }

    private TraderGoods() {}
}
