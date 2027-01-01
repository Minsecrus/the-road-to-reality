package com.trtr.scene;

import static com.trtr.scene.Pal.*;

import java.util.List;

import com.trtr.crafting.KnappingPattern;

/** 打制燧石那幅画：左边样式栏，中间皮垫上的一块燧石，右边石锤、角、敲下来的碎片和备用的燧石。摆法和刻范台一样。只用 JDK。 */
public final class KnapScene {
    /** 燧石左上角在画面里的位置，一格多大。 */
    public static final int STONE_X = 112, STONE_Y = 21, CELL = 21;
    private static final int N = KnappingPattern.SIZE;
    private static final int[] FLINT = {0x12151a, 0x2b323b, 0x4a535e, 0x78828d, 0xc2cad0}, CORTEX = {0x6b6154, 0xa99c88, 0xd8cdb8, 0xf1e9d8};
    /** 格子的角不是方方正正的：每个角往一边挪一点，石头才像石头。点中哪一格也照它算。 */
    private static final double[][] CORNERS = new double[(N + 1) * (N + 1)][];

    static {
        SceneCanvas dice = new SceneCanvas(1, 1);
        dice.seed(4021);
        for (int y = 0; y <= N; y++) {
            for (int x = 0; x <= N; x++) {
                double dx = dice.random() * 7 - 3.5, dy = dice.random() * 7 - 3.5;
                double fx = x / (double) N * 2 - 1, fy = y / (double) N * 2 - 1, round = fx * fx * fy * fy * 7; // a nodule has no corners
                CORNERS[y * (N + 1) + x] = new double[] {STONE_X + x * CELL + dx - Math.signum(fx) * round, STONE_Y + y * CELL + dy - Math.signum(fy) * round};
            }
        }
    }

    /**
     * @param shapes 各种形状留下的格；open 是此刻这块石头还打得出哪几种；chosen 是照着打的
     * @param mask   燧石还剩哪些格，没有石头是 0
     * @param made   垫上空着时，刚打成的那一件的格，没有是 0
     * @param aim    指着的那一格，没有是 −1
     * @param horn   带着压制剥片器，ready 是此刻撤销得回一片
     * @param spares 还有几块燧石
     */
    public record View(List<Integer> shapes, List<Boolean> open, int chosen, int mask, int made, int aim, boolean horn, boolean ready, int spares) {}

    private static double[] cell(int index) {
        int x = index % N, y = index / N, at = y * (N + 1) + x;
        double[] a = CORNERS[at], b = CORNERS[at + 1], c = CORNERS[at + N + 2], d = CORNERS[at + N + 1];
        return new double[] {a[0], a[1], b[0], b[1], c[0], c[1], d[0], d[1]};
    }

    /** 画面里这一点落在哪一格；不在石头上是 −1。 */
    public static int cellAt(double x, double y) {
        for (int index = 0; index < N * N; index++) {
            double[] p = cell(index);
            boolean inside = false;
            for (int i = 0, j = 6; i < 8; j = i, i += 2) {
                if (p[i + 1] > y != p[j + 1] > y && x < (p[j] - p[i]) * (y - p[i + 1]) / (p[j + 1] - p[i + 1]) + p[i]) inside = !inside;
            }
            if (inside) return index;
        }
        return -1;
    }

    private static boolean has(int mask, int x, int y) {
        return x >= 0 && y >= 0 && x < N && y < N && (mask & 1 << y * N + x) != 0;
    }

    public static void paint(SceneCanvas c, double t, View v) {
        MoldScene.room(c);
        styles(c, v);
        MoldScene.table(c);
        pad(c);
        int target = v.shapes.get(v.chosen);
        if (v.mask != 0) {
            stone(c, v.mask, 0);
            outline(c, v, target);
            if (v.aim >= 0 && has(v.mask, v.aim % N, v.aim / N)) aim(c, t, v, target);
        } else {
            if (v.made != 0) c.faded(.5, () -> stone(c, v.made, 0));
            c.dotBox(STONE_X - 4, STONE_Y - 4, CELL * N + 8, CELL * N + 8, HINT);
        }
        tools(c, v);
        c.glow(164, 50, 104, 0xffbd6b, .13);
    }

    // ---- 样式栏

    private static void styles(SceneCanvas c, View v) {
        SceneArt.panel(c, 13, 4, 50, 142, TIMBER);
        for (int i = 0; i < v.shapes.size(); i++) {
            int[] tile = MoldScene.tile(i, v.shapes.size());
            int y = tile[0], h = tile[1], shape = v.shapes.get(i);
            boolean on = i == v.chosen, open = v.open.get(i);
            SceneArt.face(c, 17, y, 42, h, on ? BRASS : TIMBER);
            c.rect(19, y + 2, 38, h - 4, on ? 0x956840 : 0x573628);
            double k = (h - 5) / (double) (CELL * N);
            c.faded(open ? 1 : .3, () -> {
                c.push();
                c.translate(38 - CELL * N * k / 2, y + 2);
                c.scale(k, k);
                c.translate(-STONE_X, -STONE_Y);
                stone(c, shape, 1);
                c.pop();
            });
            if (!open) { // broken past this one: it cannot be had out of this stone any more
                c.line(21, y + h - 4, 55, y + 3, 0xa8452a, 1);
            }
        }
    }

    // ---- 垫和石头

    private static void pad(SceneCanvas c) {
        c.seed(515);
        c.poly(0x3a2218, 84, 20, 118, 13, 176, 15, 236, 12, 246, 34, 243, 92, 249, 126, 196, 137, 130, 134, 86, 138, 80, 96, 83, 52);
        c.poly(0x8a5a38, 86, 22, 119, 15, 176, 17, 234, 14, 244, 35, 241, 92, 246, 124, 196, 134, 130, 131, 88, 135, 82, 96, 85, 52);
        for (int i = 0; i < 130; i++) c.rect(c.random(90, 236), c.random(20, 128), c.random(2, 8), 1, c.pick(0x7d4f31, 0x976643, 0x84563a));
    }

    /** 一块燧石：灰黑发亮，每一片是一个贝壳状的面。原来的皮是白的，敲过的边是黑的。flat 是样式栏里的小图，不画细纹。 */
    private static void stone(SceneCanvas c, int mask, int flat) {
        for (int index = 0; index < N * N; index++) {
            if (!has(mask, index % N, index / N)) continue;
            double[] p = cell(index).clone();
            for (int i = 0; i < 8; i += 2) {
                p[i] += 2;
                p[i + 1] += 4;
            }
            if (flat == 0) c.poly(0x2c1b13, p); // the shadow on the hide
        }
        for (int index = 0; index < N * N; index++) {
            int x = index % N, y = index / N;
            if (!has(mask, x, y)) continue;
            double[] p = cell(index);
            c.seed(900 + index * 61);
            int tone = c.random(0, 2);
            c.poly(mix(FLINT[1], FLINT[2], tone * .5), p);
            if (flat == 0) {
                // the scar of a flake: light spreads from the corner the blow came from
                double mx = (p[0] + p[4]) / 2, my = (p[1] + p[5]) / 2;
                c.poly(mix(FLINT[2], FLINT[3], tone * .3), p[0], p[1], p[2], p[3], mx + c.random(-3, 3), my + c.random(-2, 2), p[6], p[7]);
                for (int ring = 1; ring <= 3; ring++) {
                    double f = ring / 4.0;
                    c.line(p[0] + (p[2] - p[0]) * f, p[1] + (p[3] - p[1]) * f + 1, p[0] + (p[6] - p[0]) * f + 1, p[1] + (p[7] - p[1]) * f, ring == 1 ? FLINT[3] : mix(FLINT[1], FLINT[3], .35));
                }
                c.rect(mx + c.random(-5, 3), my + c.random(-4, 4), 2, 1, FLINT[4]);
            }
        }
        for (int index = 0; index < N * N; index++) { // edges: cortex where the nodule was never touched, a keen dark edge where it was struck
            int x = index % N, y = index / N;
            if (!has(mask, x, y)) continue;
            double[] p = cell(index);
            edge(c, mask, x, y - 1, y == 0, p[0], p[1], p[2], p[3], true);
            edge(c, mask, x + 1, y, x == N - 1, p[2], p[3], p[4], p[5], false);
            edge(c, mask, x, y + 1, y == N - 1, p[4], p[5], p[6], p[7], false);
            edge(c, mask, x - 1, y, x == 0, p[6], p[7], p[0], p[1], true);
        }
    }

    private static void edge(SceneCanvas c, int mask, int x, int y, boolean skin, double a, double b, double u, double w, boolean bright) {
        if (has(mask, x, y)) return;
        if (skin) c.line(a, b, u, w, bright ? CORTEX[3] : CORTEX[1], 3); else c.line(a, b, u, w, bright ? FLINT[4] : FLINT[0], 2);
    }

    /** 要留下的形状：虚线；缺了一格就红。 */
    private static void outline(SceneCanvas c, View v, int target) {
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (!has(target, x, y)) continue;
                double[] p = cell(y * N + x);
                boolean gone = !has(v.mask, x, y);
                int rgb = gone ? 0xff6b57 : 0xfff0cf;
                if (gone || !has(target, x, y - 1)) dash(c, p[0], p[1], p[2], p[3], rgb);
                if (gone || !has(target, x + 1, y)) dash(c, p[2], p[3], p[4], p[5], rgb);
                if (gone || !has(target, x, y + 1)) dash(c, p[6], p[7], p[4], p[5], rgb);
                if (gone || !has(target, x - 1, y)) dash(c, p[0], p[1], p[6], p[7], rgb);
            }
        }
    }

    private static void dash(SceneCanvas c, double a, double b, double u, double w, int rgb) {
        double n = Math.max(Math.abs(u - a), Math.abs(w - b));
        for (int i = 0; i <= n; i++) if (i % 5 < 3) c.rect(a + (u - a) * i / n, b + (w - b) * i / n, 1, 1, rgb);
    }

    /** 指着的那一格：敲得下来的边亮起来，落锤的地方有个点；要留下的是红的；里头的敲不着，只描暗边。 */
    private static void aim(SceneCanvas c, double t, View v, int target) {
        boolean can = KnappingPattern.canChip(v.mask, v.aim) && !KnappingPattern.ruined(v.mask, target), keep = has(target, v.aim % N, v.aim / N);
        double[] p = cell(v.aim);
        int rgb = !can ? 0x7a7f86 : keep ? 0xff6b57 : 0xffe19a;
        for (int i = 0; i < 8; i += 2) c.line(p[i], p[i + 1], p[(i + 2) % 8], p[(i + 3) % 8], rgb, 1);
        if (!can) return;
        double mx = (p[0] + p[4]) / 2, my = (p[1] + p[5]) / 2;
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + .6;
            c.line(mx + Math.cos(a) * 2, my + Math.sin(a) * 2, mx + Math.cos(a) * 5, my + Math.sin(a) * 5, rgb);
        }
    }

    // ---- 右边

    private static void tools(SceneCanvas c, View v) {
        MoldScene.tray(c, 4, 40, true);
        int[] cobble = {0x38332f, 0x6d665d, 0x938b7f, 0xbdb5a7, 0xded7ca};
        c.oval(299, 25, 16, 12, cobble[0]);
        c.oval(299, 24, 15, 11, cobble[2]);
        c.oval(295, 20, 9, 6, cobble[3]);
        c.oval(293, 18, 4, 2, cobble[4]);
        c.rect(310, 27, 3, 4, cobble[1]);
        MoldScene.tray(c, 46, 30, v.ready);
        Runnable horn = () -> {
            c.poly(0x2c2018, 276, 69, 284, 56, 302, 51, 324, 58, 304, 58, 290, 64, 284, 72);
            c.poly(0xc9b08a, 277, 68, 285, 57, 302, 52, 320, 57, 303, 57, 289, 63, 283, 70);
            c.line(286, 58, 302, 53, 0xf0e2c4, 1);
            c.rect(276, 66, 8, 5, 0x8a7355);
        };
        if (v.horn) c.faded(v.ready ? 1 : .6, horn); else c.faded(.28, horn);
        MoldScene.tray(c, 78, 26, false);
        int off = v.mask == 0 ? 0 : N * N - Integer.bitCount(v.mask & KnappingPattern.FULL);
        c.seed(70);
        for (int i = 0; i < off * 2; i++) {
            double x = c.random(276, 318), y = c.random(90, 97);
            c.poly(FLINT[c.random(1, 3)], x - 3, y + 2, x - 1, y - 2, x + 3, y - 1, x + 2, y + 2);
            c.rect(x - 1, y - 2, 2, 1, FLINT[4]);
        }
        MoldScene.tray(c, 106, 40, false);
        for (int i = 0; i < Math.min(v.spares, 4); i++) {
            double x = 283 + i * 11, y = 131 - i % 2 * 6;
            c.oval(x, y, 9, 7, FLINT[0]);
            c.oval(x, y, 8, 6, CORTEX[2]);
            c.oval(x + 1, y + 1, 6, 4, FLINT[2]);
            c.rect(x - 2, y - 2, 4, 1, FLINT[4]);
        }
    }

    private KnapScene() {}
}
