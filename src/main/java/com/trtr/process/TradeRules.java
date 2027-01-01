package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

/**
 * 买卖的规矩：进价低、卖价高，差价是贩运的毛利加运费，所以对着同一个人来回倒手总是亏的。
 * 行商是世上别处来的人，他的货从远处来，收走的也往远处去；他付得出的只有他带着的货和小钱。
 */
public final class TradeRules {
    /** 贩运的毛利：进价低这么多，卖价高这么多。长途商人的毛利历来在一两成。 */
    public static final double MARGIN = 0.15;
    /** 再穷的村子他也带着这么便宜的小东西。 */
    public static final double SMALL_WARES = 5;
    /** 没写来路的货从这么远来，格。 */
    public static final double FAR = 3000;

    /**
     * 一种货物：物品 id、每次到访带多少、从多远的地方来；contents 不空时每件带这些成分（物质 id → mol），
     * 用来卖只靠成分区分的东西（一粒天然铂）。since 是世上从哪个文明等级起有人做这样东西：矿、盐、种子随时都有，是 0；
     * 触媒、离心调速器这类工业品，没有那个行业就没处进货。
     */
    public record Good(String item, int since, int count, double distance, java.util.Map<String, Double> contents) {
        public Good {
            if (count <= 0 || distance < 0 || since < 0) {
                throw new IllegalArgumentException("Bad trader good " + item);
            }
            contents = contents == null ? java.util.Map.of() : java.util.Map.copyOf(contents);
        }
    }

    /** 此时世上有的货。 */
    public static List<Good> existing(List<Good> all, int civLevel) {
        List<Good> stock = new ArrayList<>();
        for (Good good : all) {
            if (good.since() <= civLevel) stock.add(good);
        }
        return stock;
    }

    /** 他卖一件要多少；carriage 是这一件摊到的运费。价值未知的货不卖（NaN）。 */
    public static double ask(double baseValue, double carriage) {
        return baseValue * (1 + MARGIN) + carriage;
    }

    /** 他收一件出多少：运走也要花钱，不值运费的不收。 */
    public static double bid(double baseValue, double carriage) {
        return Math.max(0, baseValue * (1 - MARGIN) - carriage);
    }

    /** 做得成这么大的买卖，值不值得跑这一趟：一买一卖两头都有毛利。 */
    public static boolean worthTheTrip(double turnover, double tripCost) {
        return 2 * MARGIN * turnover >= tripCost;
    }

    /** 找零：每种小钱给几件，以及找不开、留在账上的零头。 */
    public record Change(java.util.Map<String, Integer> pieces, double remainder) {}

    /**
     * 找零（docs/021 货币"找零用盐、布、铜环"，有铸币就用铸币）：把 amount 的价值用手头的小钱凑出来，先用值钱的，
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
