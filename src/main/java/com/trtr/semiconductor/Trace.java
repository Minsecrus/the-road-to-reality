package com.trtr.semiconductor;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * 一小块晶体里的痕量杂质，个/cm³。成分表只记得住千分之一摩尔，一亿个原子里的一个要另记在这里。
 * 不可变；取三位有效数字，免得同一根晶体上切下来的两片因为最后一位对不上而叠不起来。
 */
public record Trace(Map<Dopant, Double> perCm3) {
    public static final Trace NONE = new Trace(Map.of());

    public Trace {
        EnumMap<Dopant, Double> kept = new EnumMap<>(Dopant.class);
        perCm3.forEach((dopant, amount) -> {
            if (amount >= 1) kept.put(dopant, rounded(amount));
        });
        perCm3 = Collections.unmodifiableMap(kept);
    }

    static double rounded(double value) {
        if (value <= 0) return 0;
        double unit = Math.pow(10, Math.floor(Math.log10(value)) - 2);
        return Math.round(value / unit) * unit;
    }

    public static Trace of(Object... pairs) {
        Map<Dopant, Double> map = new EnumMap<>(Dopant.class);
        for (int i = 0; i < pairs.length; i += 2) map.merge((Dopant) pairs[i], ((Number) pairs[i + 1]).doubleValue(), Double::sum);
        return new Trace(map);
    }

    static Trace of(double[] amounts) {
        Map<Dopant, Double> map = new EnumMap<>(Dopant.class);
        for (Dopant dopant : Dopant.values()) map.put(dopant, amounts[dopant.ordinal()]);
        return new Trace(map);
    }

    public double of(Dopant dopant) {
        return perCm3.getOrDefault(dopant, 0.0);
    }

    double[] amounts() {
        double[] out = new double[Dopant.values().length];
        perCm3.forEach((dopant, amount) -> out[dopant.ordinal()] = amount);
        return out;
    }

    public Trace plus(Trace other) {
        Map<Dopant, Double> map = new EnumMap<>(Dopant.class);
        map.putAll(perCm3);
        other.perCm3.forEach((dopant, amount) -> map.merge(dopant, amount, Double::sum));
        return new Trace(map);
    }

    public Trace scaled(double factor) {
        Map<Dopant, Double> map = new EnumMap<>(Dopant.class);
        perCm3.forEach((dopant, amount) -> map.put(dopant, amount * factor));
        return new Trace(map);
    }

    public double donors() {
        return sum(1);
    }

    public double acceptors() {
        return sum(-1);
    }

    /** 施主减受主：正的是 n 型，负的是 p 型。 */
    public double net() {
        return donors() - acceptors();
    }

    private double sum(int charge) {
        double total = 0;
        for (var entry : perCm3.entrySet()) if (entry.getKey().charge() == charge) total += entry.getValue();
        return total;
    }
}
