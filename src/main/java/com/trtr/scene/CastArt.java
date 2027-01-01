package com.trtr.scene;

/** 陶范和范里的铸件。形状按 {@code CastShape.key()} 的名字认；铸件、型腔、金属液用的是同一个轮廓，只换配色。 */
public final class CastArt {
    /** 一只范：一块有厚度的陶板，上面是型腔。 */
    public static void mold(SceneCanvas c, String shape, double x, double y, double w, double h, int[] clay) {
        SceneArt.face(c, x, y, w, h, clay, 3);
        metal(c, shape, x, y, w, h, Pal.CAVITY);
    }

    /** 范里那件东西的轮廓，(x, y, w, h) 是整只范的框。p 从暗到亮五档。 */
    public static void metal(SceneCanvas c, String shape, double x, double y, double w, double h, int[] p) {
        double u = x + Math.round(w * .09), v = y + Math.floor(h * .5), wide = Math.round(w * .82), r = Math.round(h * .23);
        switch (shape) {
            case "sword" -> SceneArt.blade(c, u, v, wide, r, p);
            case "axe" -> SceneArt.axeHead(c, u, v, wide, Math.round(h * .18), p);
            case "pickaxe" -> pick(c, u, v, wide, r, p);
            case "shovel" -> shovel(c, u, v, wide, r, p);
            case "hoe" -> hoe(c, u, v, wide, r, p);
            case "knife" -> knife(c, u, v, wide, r, p);
            case "bell" -> bell(c, u, v, wide, r, p);
            case "plate" -> plate(c, u, v, wide, r, p);
            default -> SceneArt.bar(c, u + Math.round(wide * .17), v - r, Math.round(wide * .66), r * 2, p);
        }
    }

    /** 轮廓左右两端离范左边多远（像素）：浇到几成从这头量到那头。 */
    public static double[] span(String shape, double w, double h) {
        double u = Math.round(w * .09), wide = Math.round(w * .82), m = u + wide / 2, r = Math.round(h * .23), axe = Math.round(h * .18);
        return switch (shape) {
            case "sword" -> new double[] {u, u + wide};
            case "axe" -> new double[] {m - axe * 1.8, m + axe * 1.6 + 3};
            case "pickaxe" -> new double[] {u + 2, u + wide - 2};
            case "shovel" -> new double[] {u + 4, u + wide * .92};
            case "hoe" -> new double[] {u + wide * .2, u + wide * .8};
            case "knife" -> new double[] {u + wide * .12, u + wide * .9};
            case "bell" -> new double[] {m - r * 1.4, m + r * 1.4};
            case "plate" -> new double[] {u + wide * .18, u + wide * .82};
            default -> new double[] {u + wide * .17, u + wide * .83};
        };
    }

    /** 两头尖、中间带柄孔的弯梁。 */
    private static void pick(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double m = x + w / 2;
        c.poly(p[0], x + 2, y + r, x + w * .2, y - r * .3, m - 7, y - r, m + 7, y - r, x + w * .8, y - r * .3, x + w - 2, y + r,
                x + w * .8, y + r * .5, m + 7, y + r * .15, m - 7, y + r * .15, x + w * .2, y + r * .5);
        c.poly(p[2], x + 5, y + r - 2, x + w * .2, y - r * .3 + 1, m - 7, y - r + 1, m + 7, y - r + 1, x + w * .8, y - r * .3 + 1, x + w - 5, y + r - 2,
                x + w * .8, y + r * .2, m + 7, y, m - 7, y, x + w * .2, y + r * .2);
        c.line(x + w * .2, y - r * .3, m - 7, y - r + 1, p[4]);
        c.rect(m - 7, y - r + 1, 14, 1, p[4]);
        c.line(m + 7, y - r + 1, x + w * .8, y - r * .3, p[3]);
        c.rect(m - 5, y - r - 1, 11, r + 4, p[0]);
        c.rect(m - 4, y - r, 9, r + 2, p[2]);
        c.rect(m - 4, y - r, 9, 1, p[4]);
        c.rect(m - 2, y - r * .5, 5, 3, p[0]);
    }

    /** 一头是裤管，一头是圆角的铲面。 */
    private static void shovel(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double b = x + Math.round(w * .34), e = x + Math.round(w * .92);
        c.rect(x + 4, y - 3, b - x, 7, p[0]);
        c.rect(x + 5, y - 2, b - x, 5, p[2]);
        c.rect(x + 5, y - 2, b - x, 1, p[4]);
        c.poly(p[0], b, y - r, e - 8, y - r, e, y - 3, e, y + 4, e - 8, y + r + 1, b, y + r + 1);
        c.poly(p[2], b + 1, y - r + 1, e - 8, y - r + 1, e - 1, y - 3, e - 1, y + 3, e - 8, y + r, b + 1, y + r);
        c.rect(b + 2, y - r + 1, e - b - 11, 1, p[4]);
        c.rect(b + 2, y - 1, e - b - 9, 2, p[1]);
        c.rect(b + 2, y - 2, e - b - 9, 1, p[3]);
    }

    /** 横装的板刃，背上一个柄孔。 */
    private static void hoe(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double a = x + Math.round(w * .2), b = x + Math.round(w * .8);
        c.poly(p[0], a + 8, y - r, b - 8, y - r, b, y + r + 1, a, y + r + 1);
        c.poly(p[2], a + 9, y - r + 1, b - 9, y - r + 1, b - 1, y + r, a + 1, y + r);
        c.rect(a + 2, y + r - 2, b - a - 4, 2, p[4]);
        c.rect(a + 5, y + r - 3, b - a - 10, 1, p[3]);
        c.rect(x + w / 2 - 6, y - r - 2, 13, 8, p[0]);
        c.rect(x + w / 2 - 5, y - r - 1, 11, 6, p[2]);
        c.rect(x + w / 2 - 5, y - r - 1, 11, 1, p[4]);
        c.rect(x + w / 2 - 2, y - r + 1, 5, 2, p[0]);
    }

    /** 短柄脚，一侧开刃。 */
    private static void knife(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double a = x + Math.round(w * .12), b = x + Math.round(w * .36), e = x + Math.round(w * .9);
        c.rect(a, y - 3, b - a + 1, 5, p[0]);
        c.rect(a + 1, y - 2, b - a, 3, p[2]);
        c.poly(p[0], b, y - r * .8, e - 9, y - r * .8, e, y - r * .1, e - 12, y + r * .8, b, y + r * .8);
        c.poly(p[2], b + 1, y - r * .8 + 1, e - 9, y - r * .8 + 1, e - 2, y - r * .1, e - 12, y + r * .8 - 1, b + 1, y + r * .8 - 1);
        c.rect(b + 1, y - r * .8 + 1, e - b - 11, 1, p[1]);
        c.rect(b + 1, y + r * .8 - 2, e - b - 14, 1, p[4]);
        c.line(e - 13, y + r * .8 - 2, e - 2, y - r * .1, p[4]);
    }

    /** 钟：顶上有钮，口沿外撇。 */
    private static void bell(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double m = Math.round(x + w / 2), top = y - r - 3;
        c.rect(m - 2, top - 2, 5, 3, p[0]);
        for (int i = 0; i < r * 2 + 4; i++) {
            double f = i / (r * 2 + 3);
            long half = Math.round(r * (f < .18 ? .45 + f * 2 : f < .72 ? .81 + (f - .18) * .3 : .97 + (f - .72) * 1.5));
            c.rect(m - half, top + i, half * 2 + 1, 1, p[0]);
            c.rect(m - half + 1, top + i, half * 2 - 1, 1, p[1]);
            c.rect(m - half + 1, top + i, Math.round(half * 1.5), 1, p[2]);
            c.rect(m - half + 2, top + i, Math.round(half * .5), 1, p[3]);
            if (f > .25 && f < .6) c.rect(m - half + 3, top + i, 1, 1, p[4]);
            if (Math.abs(f - .74) < .06) c.rect(m - half + 1, top + i, half * 2 - 1, 1, p[3]);
        }
    }

    /** 微微拱起的甲片，四角有孔。 */
    private static void plate(SceneCanvas c, double x, double y, double w, double r, int[] p) {
        double a = x + Math.round(w * .18), b = x + Math.round(w * .82), h = r + 2;
        c.poly(p[0], a, y - h + 2, a + 5, y - h, b - 5, y - h, b, y - h + 2, b, y + h - 1, b - 5, y + h + 1, a + 5, y + h + 1, a, y + h - 1);
        c.rect(a + 1, y - h + 2, b - a - 1, h * 2 - 3, p[2]);
        c.rect(a + 5, y - h + 1, b - a - 9, h * 2 - 1, p[2]);
        c.rect(a + 5, y - h + 1, b - a - 9, 1, p[4]);
        c.rect(a + 3, y - 3, b - a - 5, 3, p[3]);
        c.rect(a + 5, y + h - 1, b - a - 9, 1, p[1]);
        for (double u : new double[] {a + 4, b - 5}) for (double v : new double[] {y - h + 4, y + h - 5}) c.rect(u, v, 2, 2, p[0]);
    }

    private CastArt() {}
}
