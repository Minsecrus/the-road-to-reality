package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/** 一份氮、磷、钾，mol。地里的、庄稼里的、牲口吃进去的、粪里的和化肥里的都用它，所以加减就是账（docs/020）。 */
public record Nutrients(double n, double p, double k) {
    public static final Nutrients NONE = new Nutrients(0, 0, 0);

    /** 鲜重 kg 千克、各占这么多百分数（重量）的一份。 */
    public static Nutrients ofMass(double kg, double nPercent, double pPercent, double kPercent) {
        return new Nutrients(kg * 10 * nPercent / Element.N.atomicMass(), kg * 10 * pPercent / Element.P.atomicMass(), kg * 10 * kPercent / Element.K.atomicMass());
    }

    /** 一份料里植物用得上的氮磷钾，照化学式数原子。空气里的氮气不算。 */
    public static Nutrients of(Mixture mixture) {
        double n = 0, p = 0, k = 0;
        for (var part : mixture.asMap().entrySet()) {
            Substance substance = part.getKey();
            if (substance.id().equals("nitrogen")) continue;
            var atoms = substance.formula().atoms();
            n += part.getValue() * atoms.getOrDefault(Element.N, 0);
            p += part.getValue() * atoms.getOrDefault(Element.P, 0);
            k += part.getValue() * atoms.getOrDefault(Element.K, 0);
        }
        return new Nutrients(n, p, k);
    }

    public Nutrients plus(Nutrients other) {
        return new Nutrients(n + other.n, p + other.p, k + other.k);
    }

    public Nutrients minus(Nutrients other) {
        return new Nutrients(n - other.n, p - other.p, k - other.k);
    }

    public Nutrients times(double factor) {
        return new Nutrients(n * factor, p * factor, k * factor);
    }

    /** 三样各乘各的份。 */
    public Nutrients scaled(double nShare, double pShare, double kShare) {
        return new Nutrients(n * nShare, p * pShare, k * kShare);
    }

    /** 每一样都不低于 0。 */
    public Nutrients positive() {
        return new Nutrients(Math.max(0, n), Math.max(0, p), Math.max(0, k));
    }

    public boolean isEmpty() {
        return n <= 0 && p <= 0 && k <= 0;
    }

    /** 这么多存货够给几份 wanted，最多算 1 份；哪一样先完就是哪一样说了算。 */
    public double covers(Nutrients wanted) {
        return Math.min(share(n, wanted.n), Math.min(share(p, wanted.p), share(k, wanted.k)));
    }

    private static double share(double have, double want) {
        return want <= 0 ? 1 : Math.max(0, Math.min(1, have / want));
    }

    /** 进了水能养活多少藻，折成氮的 mol：藻按 N : P = 16 : 1 长（Redfield 1934），钾不缺。 */
    public double algae() {
        return n + 16 * p;
    }
}
