package com.trtr.crafting;

import java.util.Arrays;

/**
 * 在泥面上走过的一笔，压成一串字节（docs/056 第一只范从哪里来）。坐标记到半格：这正好是画面里的一个像素，
 * 两边都从字节里读回路径，所以客户端先画的和服务端重放的是同一笔。
 * <p>头两个字节是起点；之后挪得近（两个方向都不过 {@value #NEAR} 档）的一步占一个字节，挪得远的先写 {@value #JUMP} 再写位置。
 */
public final class MoldStroke {
    /** 每格分几档。 */
    public static final int STEPS = 2;
    /** 泥面外面多记多远（档）：出了界还在拖，笔也碰不到泥。 */
    private static final int MARGIN = 4 * STEPS;
    private static final int NEAR = 7, SPAN = 2 * NEAR + 1, JUMP = 255;

    /** 路径里的一段；起点那一下两端相同。坐标是档。 */
    @FunctionalInterface
    public interface Leg {
        void go(int x0, int y0, int x1, int y1);
    }

    private final byte[] bytes;
    private int size, x, y;

    public MoldStroke(int capacity) {
        bytes = new byte[capacity];
    }

    /** 笔挪到了这里（格）。没挪动就不记；返回 false 是记不下了：把这一段送出去，接着记在 {@link #rest} 里。 */
    public boolean move(double cellX, double cellY, Leg drawn) {
        int u = Math.clamp(Math.round(cellX * STEPS), -MARGIN, MoldClay.WIDTH * STEPS + MARGIN);
        int v = Math.clamp(Math.round(cellY * STEPS), -MARGIN, MoldClay.HEIGHT * STEPS + MARGIN);
        boolean first = size == 0;
        if (!first && u == x && v == y) return true;
        int dx = u - x, dy = v - y;
        if (first) {
            put(u + MARGIN);
            put(v + MARGIN);
        } else if (Math.abs(dx) <= NEAR && Math.abs(dy) <= NEAR && size < bytes.length) {
            put((dx + NEAR) * SPAN + dy + NEAR);
        } else if (size + 3 <= bytes.length) {
            put(JUMP);
            put(u + MARGIN);
            put(v + MARGIN);
        } else {
            return false;
        }
        drawn.go(first ? u : x, first ? v : y, u, v);
        x = u;
        y = v;
        return true;
    }

    /** 记满以后的下一段：一样大，从停笔的地方接着走。 */
    public MoldStroke rest(Leg drawn) {
        MoldStroke next = new MoldStroke(bytes.length);
        next.move((double) x / STEPS, (double) y / STEPS, drawn);
        return next;
    }

    private void put(int value) {
        bytes[size++] = (byte) value;
    }

    public byte[] bytes() {
        return Arrays.copyOf(bytes, size);
    }

    /** 把一串字节读回路径。来路不明的字节也读得完：残缺的结尾丢掉，走出泥面的那几步碰不到泥。 */
    public static void replay(byte[] data, Leg leg) {
        if (data.length < 2) return;
        int x = (data[0] & 255) - MARGIN, y = (data[1] & 255) - MARGIN;
        leg.go(x, y, x, y);
        for (int at = 2; at < data.length; at++) {
            int step = data[at] & 255, u, v;
            if (step == JUMP) {
                if (at + 2 >= data.length) return;
                u = (data[++at] & 255) - MARGIN;
                v = (data[++at] & 255) - MARGIN;
            } else {
                u = x + step / SPAN - NEAR;
                v = y + step % SPAN - NEAR;
            }
            leg.go(x, y, u, v);
            x = u;
            y = v;
        }
    }
}
