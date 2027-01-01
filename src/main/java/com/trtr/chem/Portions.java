package com.trtr.chem;

import java.util.Map;

/**
 * 从一大份料里取一份：取走多少，原处就少多少，一点不差。
 *
 * <p>每炉金属的杂质都差千分之几，照原样浇出来，两炉的锭永远叠不到一起（docs/012）。这里不抹掉杂质，而是按标准的档去取：
 * 不到 1% 的是杂质，取到 R10 优先数（ISO 3，相邻两档差四分之一）里不超过锅里有的那一档；够 1% 的是有意配的合金，照原样取。
 * 零头留在锅里，跟着下一炉走，所以长久下来既不多也不少。锭上记的就是它真有的：化验、拉线、回炉都是这个数。
 *
 * <p>一个实例管一只锅接连地浇（{@link #pour}）：头一件定下成分，只要锅没加过料、没再炼过，后面的都照它，一锅浇出来叠成一摞。
 */
public final class Portions {
    /** 物品和容器上记账的最小一格，mol：铁是十万分之六克，比分析天平的感量还细。 */
    public static final double QUANTUM = 1e-6;
    private static final double QUANTA_PER_MOL = 1e6;

    private static final double[] PREFERRED = {1, 1.25, 1.6, 2, 2.5, 3.15, 4, 5, 6.3, 8};
    /** 含量（摩尔比）到了这么多就不算杂质。 */
    private static final double ALLOYING = 0.01;
    /** 再少就留在锅里不取。 */
    private static final double LEAST = 1e-7;

    /** 抹掉浮点的尾数。 */
    public static double rounded(double mol) {
        return Math.round(mol * QUANTA_PER_MOL) / QUANTA_PER_MOL;
    }

    /** 差这么一点就到上一档的也算到了，配不满的让主料少取一点。 */
    private static final double NEARLY = 1.01;

    /** 离它最近的优先数（R10）：尺寸、误差归档用。零还是零。 */
    public static double preferred(double value) {
        if (value <= 0) return 0;
        double decade = Math.pow(10, Math.floor(Math.log10(value)));
        double best = 10 * decade;
        for (double number : PREFERRED) {
            if (Math.abs(Math.log(number * decade / value)) < Math.abs(Math.log(best / value))) best = number * decade;
        }
        return best;
    }

    /** 不超过这个含量（摩尔比）的最高一档。 */
    static double grade(double share) {
        if (share < LEAST) return 0;
        if (share >= ALLOYING * (1 - 1e-9)) return share;
        double least = share * NEARLY;
        double decade = Math.pow(10, Math.floor(Math.log10(least)));
        double best = PREFERRED[0];
        for (double number : PREFERRED) {
            if (number * decade <= least) best = number;
        }
        return best * decade;
    }

    /** 整锅里成分取到档上的那部分，取到锅里有一样见底为止。从它里面按比例取多少份都是一个成分。 */
    public static Mixture graded(Mixture pool) {
        Substance main = main(pool);
        if (main == null) return pool;
        double total = pool.totalMoles();
        Mixture shares = Mixture.empty(pool.temperatureK());
        for (Map.Entry<Substance, Double> entry : pool.asMap().entrySet()) {
            if (entry.getKey() != main) shares = shares.plus(entry.getKey(), grade(entry.getValue() / total));
        }
        return filled(pool, shares.plus(main, 1 - shares.totalMoles()));
    }

    /** 同上，含量按占 base 的比例算（一锭生铁、一根钢条都是 10 mol 铁，碳、硅、锰另外跟着）。 */
    public static Mixture graded(Mixture pool, Substance base) {
        double held = pool.amountOf(base);
        if (held <= 0) return pool;
        Mixture shares = Mixture.of(pool.temperatureK(), base, 1);
        for (Map.Entry<Substance, Double> entry : pool.asMap().entrySet()) {
            if (entry.getKey() != base) shares = shares.plus(entry.getKey(), grade(entry.getValue() / held));
        }
        return filled(pool, shares);
    }

    /** 照这个配比，锅里的料最多配得出多少。 */
    private static Mixture filled(Mixture pool, Mixture shares) {
        double most = Double.MAX_VALUE;
        for (Map.Entry<Substance, Double> entry : shares.asMap().entrySet()) {
            most = Math.min(most, pool.amountOf(entry.getKey()) / entry.getValue());
        }
        return shares.scaled(most);
    }

    /** 最多的那种物质；空的返回 null。 */
    public static Substance main(Mixture mixture) {
        Substance main = null;
        double most = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                main = entry.getKey();
            }
        }
        return main;
    }

    // ---- 一只锅接连地浇

    private Mixture cast;
    private Mixture left;

    /** 浇出 mol 这么多，调用的人从锅里 {@link Mixture#minus} 掉。锅里配不出整档的了（见底了）就照原样的比例取。 */
    public Mixture pour(Mixture pool, double mol) {
        double total = pool.totalMoles();
        if (total <= mol) return pool;
        if (cast == null || !same(pool, left)) cast = graded(pool);
        Mixture piece = cast.scaled(mol / cast.totalMoles());
        if (!holds(pool, piece)) piece = pool.scaled(mol / total);
        left = pool.minus(piece);
        return piece;
    }

    private static boolean holds(Mixture pool, Mixture piece) {
        for (Map.Entry<Substance, Double> entry : piece.asMap().entrySet()) {
            if (entry.getValue() > pool.amountOf(entry.getKey()) + QUANTUM / 2) return false;
        }
        return true;
    }

    /** 锅还是上次浇完的样子：没加料，也没再炼。 */
    private static boolean same(Mixture pool, Mixture before) {
        for (Map.Entry<Substance, Double> entry : pool.asMap().entrySet()) {
            if (Math.abs(entry.getValue() - before.amountOf(entry.getKey())) > QUANTUM + 1e-3 * entry.getValue()) return false;
        }
        return pool.components().containsAll(before.components());
    }
}
