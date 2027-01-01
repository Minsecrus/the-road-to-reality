package com.trtr.chem;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 混合物：成分 → 摩尔量（ADR-006 成分列表模型）。
 * 不可变；"纯度"是本类的视图。温度随混合物整体携带。
 */
public final class Mixture {

    private final Map<Substance, Double> moles;
    private final double temperatureK;

    private Mixture(Map<Substance, Double> moles, double temperatureK) {
        this.moles = Collections.unmodifiableMap(moles);
        this.temperatureK = temperatureK;
    }

    public static Mixture empty(double temperatureK) {
        return new Mixture(new LinkedHashMap<>(), temperatureK);
    }

    public static Mixture of(double temperatureK, Substance substance, double amount) {
        Mixture m = Mixture.empty(temperatureK);
        return m.plus(substance, amount);
    }

    /** 加入/移除物质；归零或负值的成分被移除。 */
    public Mixture plus(Substance substance, double amount) {
        if (amount == 0) {
            return this;
        }
        double next = amountOf(substance) + amount;
        Map<Substance, Double> copy = new LinkedHashMap<>(moles);
        if (next <= 1e-12) {
            copy.remove(substance);
        } else {
            copy.put(substance, next);
        }
        return new Mixture(copy, temperatureK);
    }

    /** 合并另一份混合物，温度取本混合物：只在两份同温、或温度由炉子另管时用，否则见 {@link #mixedWith}。 */
    public Mixture plusAll(Mixture other) {
        Mixture out = this;
        for (Map.Entry<Substance, Double> e : other.moles.entrySet()) {
            out = out.plus(e.getKey(), e.getValue());
        }
        return out;
    }

    /** 取走一份以后剩下的。取走的比有的多时，那一样归零。 */
    public Mixture minus(Mixture part) {
        Mixture out = this;
        for (Map.Entry<Substance, Double> e : part.moles.entrySet()) {
            out = out.plus(e.getKey(), -Math.min(e.getValue(), out.amountOf(e.getKey())));
        }
        return out;
    }

    /** 整份料升高 1 K 要多少焦耳。 */
    public double heatCapacity() {
        return moles.entrySet().stream().mapToDouble(e -> e.getKey().heatCapacity(temperatureK) * e.getValue()).sum();
    }

    /** 两份料倒在一起：物质相加，冷热按各自的热容摊匀，热量不多不少。两份温度不同就用它，不用 {@link #plusAll}。 */
    public Mixture mixedWith(Mixture other) {
        double mine = heatCapacity();
        double theirs = other.heatCapacity();
        if (mine + theirs <= 0) return this;
        return plusAll(other).atTemperature((mine * temperatureK + theirs * other.temperatureK) / (mine + theirs));
    }

    /** 吸进（正）或放出（负）这么多焦耳以后。只算显热，熔化和汽化由调用的人另付。空的不变。 */
    public Mixture warmed(double joules) {
        double capacity = heatCapacity();
        return capacity <= 0 ? this : atTemperature(Math.max(0, temperatureK + joules / capacity));
    }

    /** 工业的料都不纯，不在一个温度上化开：熔化热摊在熔点以下这么宽的一段里付清。 */
    private static final double MELTING_RANGE_K = 80;

    /** 这份料热到 kelvin 时已经付掉多少熔化热，J；全固态是 0。两个温度的差就是这一段要多给的热。 */
    public double fusedJoules(double kelvin) {
        double total = 0;
        for (Map.Entry<Substance, Double> e : moles.entrySet()) {
            double melt = e.getKey().meltK();
            if (kelvin <= melt - MELTING_RANGE_K || Double.isNaN(melt)) continue;
            total += e.getValue() * e.getKey().fusionJoules() * Math.min(1, (kelvin - melt) / MELTING_RANGE_K + 1);
        }
        return total;
    }

    /**
     * 这份料连同热容 vessel（J/K）的器皿，从 kelvin 吃进 joules（负的是放出）以后几度，熔化热算在内。
     * 料自己记的温度不管，冷热由器皿的主人另记。
     */
    public double warmedFrom(double kelvin, double joules, double vessel) {
        double capacity = heatCapacity() + vessel;
        if (capacity <= 0) return kelvin;
        return settled(capacity * kelvin + fusedJoules(kelvin) + joules, capacity);
    }

    /** 存着 stored 的热（0 K 起算，含熔化热）、每热 1 K 要 slope 时的温度。熔化热摊在一段温度里，所以要解一下。 */
    public double settled(double stored, double slope) {
        double high = Math.max(0, stored / slope), low = 0;
        if (fusedJoules(high) <= 0) return high;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            if (slope * middle + fusedJoules(middle) > stored) high = middle; else low = middle;
        }
        return (low + high) / 2;
    }

    /** 按比例缩放全部成分。 */
    public Mixture scaled(double factor) {
        Map<Substance, Double> copy = new LinkedHashMap<>();
        if (factor > 0) {
            moles.forEach((substance, amount) -> {
                if (amount * factor > 1e-12) {
                    copy.put(substance, amount * factor);
                }
            });
        }
        return new Mixture(copy, temperatureK);
    }

    /** 只保留满足条件的成分。 */
    public Mixture filter(java.util.function.Predicate<Substance> keep) {
        Map<Substance, Double> copy = new LinkedHashMap<>();
        moles.forEach((substance, amount) -> {
            if (keep.test(substance)) {
                copy.put(substance, amount);
            }
        });
        return new Mixture(copy, temperatureK);
    }

    /** 去掉当前温度下为气态的成分（敞开设备每步排气，016 求解规则 7）。 */
    public Mixture withoutGases() {
        return filter(substance -> substance.phaseAt(temperatureK) != Substance.Phase.GAS);
    }

    public boolean isEmpty() {
        return moles.isEmpty();
    }

    public Mixture atTemperature(double temperatureK) {
        return new Mixture(new LinkedHashMap<>(moles), temperatureK);
    }

    public double amountOf(Substance substance) {
        return moles.getOrDefault(substance, 0.0);
    }

    public boolean contains(Substance substance) {
        return amountOf(substance) > 0;
    }

    public double totalMoles() {
        return moles.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public double totalMass() {
        return moles.entrySet().stream()
                .mapToDouble(e -> e.getKey().molarMass() * e.getValue())
                .sum();
    }

    /** 纯度：这种物质占总重量的比例（ADR-006）。成色、品位、百分数一律按重量，天平称的就是重量。 */
    public double purityOf(Substance substance) {
        double total = totalMass();
        return total <= 0 ? 0 : amountOf(substance) * substance.molarMass() / total;
    }

    /** 某元素占总重量的百分数，化合物里的也算。冶金上说的“锡一成”“钨 18%”都是重量，不是原子数。 */
    public double weightPercent(Element element) {
        double total = totalMass();
        if (total <= 0) return 0;
        double wanted = 0;
        for (Map.Entry<Substance, Double> e : moles.entrySet()) {
            Integer atoms = e.getKey().formula().atoms().get(element);
            if (atoms != null) wanted += atoms * e.getValue();
        }
        return 100 * wanted * element.atomicMass() / total;
    }

    public double temperatureK() {
        return temperatureK;
    }

    public Set<Substance> components() {
        return moles.keySet();
    }

    public Map<Substance, Double> asMap() {
        return moles;
    }
}
