package com.trtr.scene;

import static com.trtr.scene.Pal.*;

/** 各台机器共用的画法：砖、炭、木柴、罐、范、火、烟、火色标尺。都画在 {@link SceneCanvas} 上，t 是秒。 */
public final class SceneArt {
    // ---- 料和零件

    public static void brick(SceneCanvas c, double x, double y, double w, double h, int[] p) {
        c.rect(x, y, w, h, p[0]);
        c.rect(x + 1, y, w - 2, h - 3, p[1]);
        c.rect(x + 1, y + 1, w - 3, 1, p[2]);
        c.rect(x + 1, y + 2, 1, h - 5, p[2]);
        for (int i = 0; i < w * h / 58; i++) {
            int u = c.random(x + 2, x + w - 6), v = c.random(y + 2, y + h - 4), wide = c.random(1, 4), high = c.random(1, 2);
            c.rect(u, v, wide, high, c.pick(p[0], p[3], p[1]));
        }
    }

    public static void rock(SceneCanvas c, double x, double y, double k, int[] p) {
        c.poly(p[0], x - k, y - 1, x - k * .6, y - k * .7, x + k * .43, y - k * .82, x + k, y - k * .2, x + k * .78, y + k * .54, x - k * .57, y + k * .65);
        c.poly(p[1], x - k + 1, y - 1, x - k * .55, y - k * .65, x + k * .42, y - k * .73, x + k - 1, y - k * .18, x + k * .4, y + k * .34, x - k * .6, y + k * .42);
        c.poly(p[2], x - k + 1, y - 1, x - k * .55, y - k * .65, x + k * .42, y - k * .73, x + k * .1, y - k * .1, x - k * .58, y + k * .12);
        c.line(x - k * .48, y - k * .62, x + k * .03, y - k * .66, p[3]);
    }

    public static void face(SceneCanvas c, double x, double y, double w, double h, int[] p) {
        face(c, x, y, w, h, p, 2);
    }

    /** 一块有厚度的板。 */
    public static void face(SceneCanvas c, double x, double y, double w, double h, int[] p, double depth) {
        c.rect(x, y, w, h, p[0]);
        c.rect(x + 1, y + 1, w - 2, h - 2, p[1]);
        c.rect(x + 1, y + 1, w - 2, h - depth - 1, p[3]);
        c.rect(x + depth, y + depth, w - depth - 1, h - 2 * depth, p[2]);
        c.rect(x + depth, y + 1, w - 2 * depth, 1, p[4]);
    }

    public static void pin(SceneCanvas c, double x, double y, int[] p, int k) {
        c.oval(x, y, k + 1, k + 1, p[0]);
        c.oval(x, y, k, k, p[3]);
        c.rect(x - 1, y - 1, 2, 1, p[4]);
        c.rect(x - 1, y, 3, 1, p[1]);
    }

    public static void panel(SceneCanvas c, double x, double y, double w, double h, int[] p) {
        face(c, x, y, w, h, p, 3);
        for (double u : new double[] {x + 6, x + w - 7}) for (double v : new double[] {y + 6, y + h - 7}) pin(c, u, v, IRON, 1);
    }

    /** 圆柱面；along 时轴是竖的。 */
    public static void band(SceneCanvas c, double x, double y, double w, double h, int[] p, boolean along) {
        double size = along ? w : h;
        for (int i = 0; i < size; i++) {
            double a = i / size;
            int shade = i == 0 || i == size - 1 ? 0 : a < .14 ? 2 : a < .25 ? 3 : a < .32 ? 4 : a < .5 ? 3 : a < .8 ? 2 : 1;
            if (along) c.rect(x + i, y, 1, h, p[shade]); else c.rect(x, y + i, w, 1, p[shade]);
        }
    }

    public static void wheel(SceneCanvas c, double x, double y, double r, int[] p, double angle, int spokes) {
        double[][] rings = {{r + 1, 0}, {r, 1}, {r - 2, 3}, {r - 3, 2}, {r - 5, 0}};
        for (double[] ring : rings) c.oval(x, y, ring[0], ring[0], p[(int) ring[1]]);
        for (int j = 0; j < spokes; j++) {
            double a = angle + Math.PI * 2 * j / spokes, u = x + Math.cos(a) * (r - 3), v = y + Math.sin(a) * (r - 3);
            c.line(x - 1, y - 1, u - 1, v - 1, p[1], 3);
            c.line(x, y - 1, u, v - 1, p[3], 2);
        }
        pin(c, x, y, BRASS, 3);
        double u = x + Math.cos(angle) * (r - 2), v = y + Math.sin(angle) * (r - 2);
        c.rect(u - 2, v - 2, 5, 5, p[0]);
        c.rect(u - 1, v - 2, 3, 4, 0xfff2c3);
    }

    /** 罐或坩埚，(x, y) 是口沿中心；neck 是收口的罐。 */
    public static void vessel(SceneCanvas c, double x, double y, double r, int[] p, boolean neck) {
        for (int i = 0; i < r * 1.7; i++) {
            double f = i / r;
            long w = Math.round(r * (neck ? f < .28 ? .55 : f < .7 ? .55 + (f - .28) : f < 1.16 ? .97 : 1.4 - f * .4 : f < .25 ? .98 : 1 - .2 * f));
            c.rect(x - w, y + i, w * 2 + 1, 1, p[0]);
            c.rect(x - w + 1, y + i, w * 2 - 2, 1, p[1]);
            c.rect(x - w + 1, y + i, Math.round(w * 1.53), 1, p[2]);
            c.rect(x - w + 2, y + i, Math.round(w * .51), 1, p[3]);
            if (f > .52 && f < .9) c.rect(x - w + 3, y + i, Math.max(1, Math.round(w * .17)), 1, p[4]);
            if (Math.abs(f - 1.09) < .1) c.rect(x - w + 1, y + i, w * 2 - 2, 1, p[f > 1.09 ? 1 : 3]);
        }
        double n = Math.round(r * (neck ? .64 : 1));
        c.oval(x, y, n + 1, Math.floor(n * .34) + 1, p[1]);
        c.oval(x, y - 1, n + 1, Math.floor(n * .34), p[4]);
        c.oval(x, y - 1, n - 1, Math.max(1, Math.floor(n * .27)), p[0]);
    }

    /** 一块锭或砖。 */
    public static void bar(SceneCanvas c, double x, double y, double w, double h, int[] p) {
        c.poly(p[0], x, y + h, x + 3, y + 1, x + w - 4, y + 1, x + w, y + h - 2, x + w - 1, y + h + 2, x, y + h + 2);
        c.poly(p[2], x + 1, y + h, x + 3, y, x + w - 4, y, x + w - 1, y + h);
        c.rect(x + 3, y, w - 6, Math.ceil(h * .4), p[4]);
        c.rect(x + 2, y + Math.ceil(h * .4), w - 3, 1, p[3]);
        c.rect(x + 1, y + h, w - 1, 1, p[1]);
    }

    public static void blade(SceneCanvas c, double x, double y, double w, double k, int[] p) {
        double b = x + Math.round(w * .21), d = x + Math.round(w * .82);
        c.rect(x, y - Math.ceil(k * .46), b - x + 1, Math.ceil(k * .9) + 1, p[1]);
        c.rect(x, y - 1, b - x, 2, p[3]);
        c.poly(p[0], b, y - k, d, y - k, x + w, y + 1, d, y + k + 1, b, y + k + 1);
        c.poly(p[2], b + 1, y - k + 1, d, y - k + 1, x + w - 2, y, d, y + k, b + 1, y + k);
        c.poly(p[3], b + 1, y - k + 1, d, y - k + 1, x + w - 2, y, b + 1, y + 1);
        c.rect(b, y, Math.floor(w * .68), 1, p[4]);
        c.rect(b + 1, y - k, Math.round(w * .55), 1, p[4]);
    }

    public static void axeHead(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double a = x + w / 2 - r * 1.8, b = x + w / 2 + r * 1.6;
        c.poly(0x352221, a, y - r * .9, b - 1, y - 2 * r, b + 3, y + r * 2, a + 1, y + r);
        c.poly(p[2], a + 2, y - r * .85, b - 1, y - r * 1.8, b + 1, y + 1.8 * r, a + 2, y + r * .9);
        c.line(a + 1, y - r * .9, b, y - r * 2, p[4]);
        c.line(b - 2, y - r * 1.82, b + 1, y + r * 1.78, p[4], 2);
        c.rect(a + 2, y - r * .82, r, Math.round(r * 1.71), p[1]);
    }

    public static void log(SceneCanvas c, double x, double y, double w, double k) {
        c.rect(x - 1, y - 1, w + 2, k + 2, 0x341e20);
        c.rect(x, y, w, k, 0x64351f);
        c.rect(x + 1, y, w - 1, 2, 0xcc7b3a);
        c.rect(x + 5, y + 3, w * .48, 1, 0x96512c);
        c.rect(x + w - k + 1, y, k - 1, k, 0xedaa59);
        c.rect(x + w - k + 2, y + 1, k - 3, k - 2, 0xb46930);
        c.rect(x + w - k + 3, y + 2, k - 5, k - 4, 0xe89945);
    }

    /** 拱形的洞口。 */
    public static void arch(SceneCanvas c, double x, double y, double w, double h, int rgb) {
        c.rect(x, y + 12, w, h - 12, rgb);
        c.rect(x + 4, y + 7, w - 8, 8, rgb);
        c.rect(x + 10, y + 3, w - 20, 6, rgb);
        c.rect(x + 20, y, w - 40, 5, rgb);
    }

    // ---- 场景

    /** 作坊的背景：砖墙、木地板、墙角的炭。画得比画布大一圈，调用前先平移 (−8, −8 或 0)。 */
    public static void workshop(SceneCanvas c) {
        c.seed(136);
        c.rect(0, 0, 360, 188, 0x251c23);
        int[][] wall = {{0x30232a, 0x413136, 0x564041, 0x4a3537}, {0x2c2328, 0x372c30, 0x463439, 0x433234}, {0x382a30, 0x493336, 0x583d3c, 0x583b39}};
        for (int row = 0; row < 4; row++) for (int x = -(row % 2) * 28; x < 360; x += 56) brick(c, x, row * 18, 55, 17, c.pick(wall));
        c.rect(0, 61, 360, 4, 0x241a1b);
        c.rect(0, 65, 360, 4, 0x604035);
        c.rect(0, 66, 360, 1, 0x79503a);
        for (int i = 0; i < 6; i++) {
            int y = 69 + i * 21;
            c.rect(0, y, 360, 20, c.pick(0x684330, 0x694633, 0x66402e));
            c.rect(0, y, 360, 1, 0x986240);
            c.rect(0, y + 18, 360, 2, 0x48302a);
            for (int j = 0; j < 67; j++) {
                int u = c.random(0, 359), v = c.random(y + 2, y + 17), w = c.random(1, 23);
                c.rect(u, v, w, 1, c.pick(0x563626, 0x775039, 0x7c4c31, 0x603c2b));
            }
            int seam = (i * 157 + 53) % 360;
            c.rect(seam, y, 2, 20, 0x352321);
            c.rect(seam + 5, y + 6, 2, 2, 0x42302d);
        }
        for (int i = 0; i < 160; i++) {
            int u = c.random(3, 356), v = c.random(70, 170), w = c.random(1, 3);
            c.rect(u, v, w, 1, c.pick(0x3e2825, 0x925937, 0x85532f, 0x412927));
        }
        c.oval(174, 146, 94, 13, 0x36211f);
        c.oval(60, 138, 47, 6, 0x3e2823);
        c.oval(301, 120, 47, 7, 0x3d251f);
        for (int i = 0; i < 19; i++) rock(c, c.random(14, 91), c.random(70, 79), c.random(3, 7), COAL);
        for (int i = 0; i < 22; i++) rock(c, c.random(240, 336), c.random(70, 82), c.random(3, 6), COAL);
    }

    /** 炉火，中心在 (180, 125)；hard 是鼓着风。 */
    public static void fire(SceneCanvas c, double t, boolean hard) {
        c.glow(180, 125, hard ? 94 : 59, 0xff580d, hard ? .63 : .39);
        for (int i = 0; i < 12; i++) {
            double x = 150 + i * 5;
            long reach = (hard ? 23 : 11) + Math.round(4 * Math.sin(t * 6 + i * 1.1) + 4 * Math.sin(t * 4 + i * .3));
            for (int k = 0; k <= reach; k += 2) {
                long dx = Math.round(2 * Math.sin(k * .3 + t * 4 + i) + (hard ? k * .18 : 0)), wide = 2 + Math.round(5.0 * (reach - k) / Math.max(1, reach));
                int hue = k > reach * .74 ? 0xe74d17 : k > reach * .5 ? 0xff8c1f : hard ? 0xffd353 : 0xffae31;
                c.rect(x + dx - wide / 2.0, 132 - k, wide, 3, hue);
                if (k < reach * .46) c.rect(x + dx - 1, 132 - k, 3, 3, hard ? 0xffffc4 : 0xffdf66);
            }
        }
        c.seed(61);
        int[][] bed = {EMBER, {0x321622, 0x632324, 0xc03919, 0xffab29}, COAL};
        for (int i = 0; i < 24; i++) {
            int x = c.random(148, 211), y = c.random(133, 140), k = c.random(3, 6);
            rock(c, x, y, k, c.pick(bed));
        }
        for (int i = 0; i < (hard ? 16 : 5); i++) {
            double z = (t * (hard ? 23 : 13) + i * 7) % 30;
            c.rect(149 + (i * 11) % 54 + Math.round(z * .13), 129 - z, 1, 2, z < 20 ? 0xffe997 : 0xf58232);
        }
        c.glow(180, 126, hard ? 44 : 30, 0xff9735, hard ? .54 : .33);
    }

    public static void smoke(SceneCanvas c, double t, double x, double y, boolean dark, int puffs) {
        for (int i = 0; i < puffs; i++) {
            double z = (t * 9 + i * 6.1) % 34, sway = Math.round(z * .22 + 2 * Math.sin(t * 1.5 + i));
            c.faded((1 - z / 34) * .55, () -> c.oval(x + sway, Math.round(y - z), 2 + z * .11, Math.round(2 + z * .09), dark ? 0x2b2528 : 0xb9a99c));
        }
    }

    // ---- 火色标尺

    public static final double SCALE_LOW_K = 700, SCALE_HIGH_K = 1600;

    private static long scaleY(double kelvin, double top, double bottom) {
        return Math.round(bottom - Math.clamp((kelvin - SCALE_LOW_K) / (SCALE_HIGH_K - SCALE_LOW_K), 0, 1) * (bottom - top));
    }

    /**
     * 共用的火色标尺。亮到哪里就是现在的火色；左边的尖标是工艺要到的火色（needs，K）；右边的虚线是照现在的备料能烧到哪里
     * （reach，没有就给 0）。够不着时把差的那一截画成斜纹。只有火色没有数字：没接仪器时人看得到的就是这些。
     */
    public static void fireScale(SceneCanvas c, double t, double x, double top, double bottom, double kelvin, double reach, double... needs) {
        long now = scaleY(kelvin, top, bottom);
        face(c, x - 3, top - 4, 15, bottom - top + 9, IRON);
        c.rect(x - 1, top - 2, 11, bottom - top + 5, 0x15181d);
        for (double y = top; y <= bottom; y++) {
            int colour = Pal.fire(SCALE_LOW_K + (bottom - y) / (bottom - top) * (SCALE_HIGH_K - SCALE_LOW_K));
            c.rect(x, y, 9, 1, y >= now && kelvin > SCALE_LOW_K ? colour : Pal.mix(colour, 0x171317, .66));
        }
        for (double edge : new double[] {800, 1000, 1150, 1300, 1450}) {
            c.rect(x, scaleY(edge, top, bottom), 2, 1, 0x120e10);
            c.rect(x + 7, scaleY(edge, top, bottom), 2, 1, 0x120e10);
        }
        if (kelvin > SCALE_LOW_K) {
            c.rect(x - 1, now, 11, 1, 0xfff6d0);
            c.glow(x + 4, now, 13, Pal.fire(kelvin), .5);
        }
        double most = 0;
        for (double need : needs) {
            most = Math.max(most, need);
            long y = scaleY(need, top, bottom);
            c.rect(x, y, 9, 1, 0xe9fbff);
            for (int i = 0; i < 4; i++) c.rect(x - 4 - i, y - i, 1, i * 2 + 1, 0xe9fbff);
            c.rect(x - 8, y - 4, 1, 9, 0x1c2024);
        }
        if (reach <= SCALE_LOW_K) return;
        long y = scaleY(reach, top, bottom);
        for (long j = now - 2; j > y; j -= 3) c.rect(x + 13, j, 1, 2, 0xf4d79a);
        c.rect(x + 12, y, 5, 1, 0xffe9b4);
        c.rect(x + 13, y + 1, 3, 1, 0xffe9b4);
        c.rect(x + 14, y - 1, 1, 1, 0xffe9b4);
        if (most <= reach) return;
        long z = scaleY(most, top, bottom);
        int stripe = Math.floor(t * 2.4) % 2 == 0 ? 0xff6b57 : 0xa8342d;
        for (long j = z + 1; j < y; j++) for (int i = 0; i < 9; i++) if ((i + j) % 4 < 2) c.rect(x + i, j, 1, 1, stripe);
        for (int i = -2; i <= 2; i++) {
            c.rect(x + 14 + i, z + i, 1, 1, 0xff8a70);
            c.rect(x + 14 + i, z - i, 1, 1, 0xff8a70);
        }
    }

    private SceneArt() {}
}
