package com.trtr.crafting;

import java.util.BitSet;

/**
 * 一块湿范坯的泥面：{@value #WIDTH}×{@value #HEIGHT} 格，刮掉的记 1。纯 Java：客户端先画、服务端照同一笔重放，用的都是它。
 * <p>泥只在坯上和旁边那一小堆之间来回：堆里有多少就是刮掉了多少，所以补不出比挖走的更多的泥，也不另记一个会对不上的数。
 */
public final class MoldClay {
    public static final int WIDTH = 80, HEIGHT = 40;
    /** 刮刀口和泥团的半径（格）。泥团小一圈，补得进刮刀刮过头的窄边。 */
    public static final double SCRAPER = 3.3, LUMP = 2.7;
    /** 轮廓里刮到这么多、线外不超过这么多（都按轮廓的面积算）就成了。没有现实的数可依：是原型里试出来的手感。 */
    public static final double ENOUGH = 0.93, SLIPS = 0.10;

    /** 刮得怎么样：轮廓里刮掉的份额，和刮过线的（按轮廓面积算）。 */
    public record Fit(double inside, double over) {
        public boolean good() {
            return inside >= ENOUGH && over <= SLIPS;
        }
    }

    private final BitSet dug = new BitSet(WIDTH * HEIGHT);

    public MoldClay() {}

    public MoldClay(BitSet saved) {
        dug.or(saved);
        if (dug.length() > WIDTH * HEIGHT) dug.clear(WIDTH * HEIGHT, dug.length());
    }

    public MoldClay copy() {
        return new MoldClay(dug);
    }

    /** 刮掉了哪些格；是一份拷贝，改它不动泥面。 */
    public BitSet dug() {
        return (BitSet) dug.clone();
    }

    public boolean dug(int x, int y) {
        return x >= 0 && y >= 0 && x < WIDTH && y < HEIGHT && dug.get(y * WIDTH + x);
    }

    public boolean untouched() {
        return dug.isEmpty();
    }

    /** 挖出来堆在一边的泥，和格子一样的单位。 */
    public int heap() {
        return dug.cardinality();
    }

    /** 走一段：fill 是拿泥团补，不然是刮。坐标是 {@link MoldStroke} 的档。 */
    public void leg(int x0, int y0, int x1, int y1, boolean fill) {
        double ax = (double) x0 / MoldStroke.STEPS, ay = (double) y0 / MoldStroke.STEPS;
        double dx = (double) x1 / MoldStroke.STEPS - ax, dy = (double) y1 / MoldStroke.STEPS - ay, length = dx * dx + dy * dy;
        double r = fill ? LUMP : SCRAPER;
        int left = Math.max(0, (int) Math.floor(Math.min(ax, ax + dx) - r)), right = Math.min(WIDTH - 1, (int) Math.ceil(Math.max(ax, ax + dx) + r));
        int top = Math.max(0, (int) Math.floor(Math.min(ay, ay + dy) - r)), bottom = Math.min(HEIGHT - 1, (int) Math.ceil(Math.max(ay, ay + dy) + r));
        for (int y = top; y <= bottom; y++) {
            for (int x = left; x <= right; x++) {
                int at = y * WIDTH + x;
                if (dug.get(at) != fill) continue; // already as this stroke would leave it
                double u = x + 0.5 - ax, v = y + 0.5 - ay; // from the start of the leg to the middle of the cell
                double along = length == 0 ? 0 : Math.clamp((u * dx + v * dy) / length, 0, 1);
                double offX = u - along * dx, offY = v - along * dy;
                if (offX * offX + offY * offY <= r * r) dug.set(at, !fill);
            }
        }
    }

    /** 重放一整笔（{@link MoldStroke#bytes}）。 */
    public void stroke(byte[] path, boolean fill) {
        MoldStroke.replay(path, (x0, y0, x1, y1) -> leg(x0, y0, x1, y1, fill));
    }

    public void smooth() {
        dug.clear();
    }

    /** 拿现物压出它的轮廓；挤出来的泥也归到那一小堆。泥上有刮痕时压不出干净的型腔，要先抹平：返回 false。 */
    public boolean press(BitSet outline) {
        if (!untouched()) return false;
        dug.or(outline);
        return true;
    }

    public Fit fit(BitSet outline) {
        BitSet inside = dug();
        inside.and(outline);
        double area = Math.max(1, outline.cardinality());
        return new Fit(inside.cardinality() / area, (dug.cardinality() - inside.cardinality()) / area);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof MoldClay clay && clay.dug.equals(dug);
    }

    @Override
    public int hashCode() {
        return dug.hashCode();
    }
}
