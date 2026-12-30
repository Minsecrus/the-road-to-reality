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

    /**
     * 一种货物：物品 id、解锁等级、每次到访带多少、运费系数；contents 不空时每件带这些成分（物质 id → mol），
     * 用来卖只靠成分区分的东西（一粒天然铂）。
     */
    public record Good(String item, int minLevel, int count, double freight, java.util.Map<String, Double> contents) {
        public Good {
            if (count <= 0 || freight < 1 || minLevel < 0) {
                throw new IllegalArgumentException("Bad trader good " + item);
            }
            contents = contents == null ? java.util.Map.of() : java.util.Map.copyOf(contents);
        }

        /** 一种不带成分的货。 */
        public Good(String item, int minLevel, int count, double freight) {
            this(item, minLevel, count, freight, java.util.Map.of());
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

    /** 找零：每种小钱给几件，以及找不开、留在账上的零头。 */
    public record Change(java.util.Map<String, Integer> pieces, double remainder) {}

    /**
     * 铸币以前的找零（docs/021 货币"找零用盐、布、铜环"）：把 amount 的价值用手头的小钱凑出来，先用值钱的，
     * 每种不超过手头的件数，凑不满的零头留在账上。价值 ≤ 0 的小钱不用。
     *
     * @param values 每种小钱一件值多少
     * @param available 每种小钱手头有几件
     */
    public static Change change(double amount, java.util.Map<String, Double> values, java.util.Map<String, Integer> available) {
        java.util.Map<String, Integer> pieces = new java.util.LinkedHashMap<>();
        double left = amount;
        List<String> kinds = new ArrayList<>(values.keySet());
        kinds.sort((a, b) -> Double.compare(values.get(b), values.get(a)));
        for (String kind : kinds) {
            double value = values.get(kind);
            int have = available.getOrDefault(kind, 0);
            if (!(value > 0) || have <= 0 || !Double.isFinite(value)) continue;
            int count = (int) Math.min(have, Math.floor(left / value + 1e-9));
            if (count > 0) {
                pieces.put(kind, count);
                left -= count * value;
            }
        }
        return new Change(pieces, Math.max(0, left));
    }

    public static boolean canAfford(double credit, double price) {
        return Double.isFinite(price) && credit + 1e-9 >= price;
    }

    private TradeRules() {}
}
