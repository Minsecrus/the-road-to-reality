package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

/**
 * 行商（docs/021 行商与商路）：货物随文明等级解锁，只卖原料；卖价 = 基准价值 × 运费系数，
 * 收购按本地价格。以物易物记在聚落的账上：卖给行商的东西折成余额，买货从余额里扣，余额不能为负。
 */
public final class TradeRules {
    /** 默认的长途运费系数（没有道路时）。 */
    public static final double DEFAULT_FREIGHT = 1.5;

    /** 一种货物：物品 id、解锁等级、每次到访带多少、运费系数。 */
    public record Good(String item, int minLevel, int count, double freight) {
        public Good {
            if (count <= 0 || freight < 1 || minLevel < 0) {
                throw new IllegalArgumentException("Bad trader good " + item);
            }
        }
    }

    /** 这个文明等级下行商带的货。 */
    public static List<Good> stock(List<Good> all, int civLevel) {
        List<Good> stock = new ArrayList<>();
        for (Good good : all) {
            if (good.minLevel() <= civLevel) stock.add(good);
        }
        return stock;
    }

    /** 行商的卖价：含运费。价值未知的货不卖（NaN）。 */
    public static double sellPrice(double baseValue, double freight) {
        return baseValue * freight;
    }

    public static boolean canAfford(double credit, double price) {
        return Double.isFinite(price) && credit + 1e-9 >= price;
    }

    private TradeRules() {}
}
