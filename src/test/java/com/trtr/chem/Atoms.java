package com.trtr.chem;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** 测试用的原子账：把一步前后的混合物、溶液加起来逐元素对账。 */
public final class Atoms {
    private final Map<Element, Double> count = new EnumMap<>(Element.class);

    public static Atoms of(Mixture... parts) {
        Atoms atoms = new Atoms();
        for (Mixture part : parts) atoms.add(part);
        return atoms;
    }

    /** 溶液连同它的水、溶质和悬浮物，再加上别的部分。 */
    public static Atoms of(Solution solution, Mixture... parts) {
        return of(parts).add(TRTRSubstances.WATER, solution.waterMb() / Solution.WATER_MOLAR_MASS)
                .add(solution.solutes()).add(solution.suspended());
    }

    public Atoms add(Mixture mixture) {
        mixture.asMap().forEach(this::add);
        return this;
    }

    public Atoms add(Atoms other) {
        other.count.forEach((element, n) -> count.merge(element, n, Double::sum));
        return this;
    }

    public Atoms add(Substance substance, double moles) {
        substance.formula().atoms().forEach((element, n) -> count.merge(element, n * moles, Double::sum));
        return this;
    }

    public double get(Element element) {
        return count.getOrDefault(element, 0.0);
    }

    /** 除 except 外（没有入账的，例如空气里的氧），每种元素前后都一样多。 */
    public static void assertConserved(Atoms before, Atoms after, String message, Element... except) {
        for (Element element : Element.values()) {
            if (!List.of(except).contains(element)) {
                assertEquals(before.get(element), after.get(element), 1e-6, message + ": " + element);
            }
        }
    }
}
