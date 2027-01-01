package com.trtr.process;

import java.util.ArrayList;
import java.util.List;

/**
 * 一堆存着的东西，会坏的按还能放几天分成几批（{@link Freshness}，按常温折算的天数），不会坏的只有一批。
 * 进来一批是一批，不重新算；过一天都老一点，到头的扔掉；先拿出去的是快坏的。
 */
public final class Hoard {
    /** 不会坏。 */
    public static final double FOREVER = Double.POSITIVE_INFINITY;

    /** @param left 在常温下还能放几天 */
    public record Batch(double left, double amount) {}

    private final List<Batch> batches = new ArrayList<>();

    public Hoard() {}

    public Hoard(double left, double amount) {
        add(left, amount);
    }

    public Hoard(List<Batch> batches) {
        batches.forEach(batch -> add(batch.left(), batch.amount()));
    }

    /** 快坏的在前。 */
    public List<Batch> batches() {
        return List.copyOf(batches);
    }

    public double total() {
        double total = 0;
        for (Batch batch : batches) total += batch.amount();
        return total;
    }

    /** 还能放至多 left 天的有多少。 */
    public double within(double left) {
        double total = 0;
        for (Batch batch : batches) if (batch.left() <= left) total += batch.amount();
        return total;
    }

    public void add(double left, double amount) {
        if (!(amount > 0)) return;
        int at = 0;
        while (at < batches.size() && batches.get(at).left() < left) at++;
        if (at < batches.size() && batches.get(at).left() == left) batches.set(at, new Batch(left, batches.get(at).amount() + amount));
        else batches.add(at, new Batch(left, amount));
    }

    /** 取出 amount，不够就有多少取多少；快坏的先拿。返回拿的是哪几批。 */
    public List<Batch> take(double amount) {
        List<Batch> taken = new ArrayList<>();
        double left = amount;
        while (left > 1e-12 && !batches.isEmpty()) {
            Batch first = batches.removeFirst();
            double part = Math.min(left, first.amount());
            taken.add(new Batch(first.left(), part));
            left -= part;
            if (first.amount() - part > 1e-9) batches.addFirst(new Batch(first.left(), first.amount() - part));
        }
        return taken;
    }

    /** 过一天，冷热折成常温的 rate 天：都老这么多，坏了的扔掉。返回扔了多少。 */
    public double age(double rate) {
        double lost = 0;
        List<Batch> kept = new ArrayList<>();
        for (Batch batch : batches) {
            double left = batch.left() - rate;
            if (left < 0) lost += batch.amount();
            else kept.add(new Batch(left, batch.amount()));
        }
        batches.clear();
        batches.addAll(kept);
        return lost;
    }
}
