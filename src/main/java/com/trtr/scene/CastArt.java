package com.trtr.scene;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 陶范和范里的铸件：铸件、型腔、金属液是同一个轮廓，只换配色，不认是哪种金属。
 * 形状就是刻范时刮的那一份（{@link MoldArt}），这里只补上刻不出来、靠失蜡法做的钟。
 */
public final class CastArt {
    private static final Map<String, double[]> SPANS = new ConcurrentHashMap<>();

    /** 一只范：一块有厚度的陶板，上面是型腔。 */
    public static void mold(SceneCanvas c, String shape, double x, double y, double w, double h, int[] clay) {
        SceneArt.face(c, x, y, w, h, clay, 3);
        metal(c, shape, x, y, w, h, Pal.CAVITY);
    }

    /** 范里那件东西，(x, y, w, h) 是整只范的框。p 从暗到亮五档。 */
    public static void metal(SceneCanvas c, String shape, double x, double y, double w, double h, int[] p) {
        if (MoldArt.knows(shape)) MoldArt.draw(c, shape, x + 5, y + 4, w - 10, h - 9, p);
        else bell(c, x + w / 2, y + 4, Math.round(h * .23), p);
    }

    /** 那件东西左右两端离范左边多远（像素）：浇到几成从这头量到那头。照画出来的量，形状改了也对得上。 */
    public static double[] span(String shape, int w, int h) {
        return SPANS.computeIfAbsent(shape + w + "x" + h, key -> {
            SceneCanvas c = new SceneCanvas(w, h);
            metal(c, shape, 0, 0, w, h, Pal.CAVITY);
            int left = w, right = 0;
            for (int i = 0; i < c.pixels.length; i++) {
                if (c.pixels[i] == 0) continue;
                left = Math.min(left, i % w);
                right = Math.max(right, i % w + 1);
            }
            return new double[] {left, right};
        });
    }

    /** 钟：顶上有钮，口沿外撇。 */
    private static void bell(SceneCanvas c, double middle, double top, double r, int[] p) {
        double m = Math.round(middle);
        c.rect(m - 2, top - 2, 5, 3, p[0]);
        for (int i = 0; i < r * 2 + 10; i++) {
            double f = i / (r * 2 + 9);
            long half = Math.round((r + 2) * (f < .18 ? .45 + f * 2 : f < .72 ? .81 + (f - .18) * .3 : .97 + (f - .72) * 1.5));
            c.rect(m - half, top + i, half * 2 + 1, 1, p[0]);
            c.rect(m - half + 1, top + i, half * 2 - 1, 1, p[1]);
            c.rect(m - half + 1, top + i, Math.round(half * 1.5), 1, p[2]);
            c.rect(m - half + 2, top + i, Math.round(half * .5), 1, p[3]);
            if (f > .25 && f < .6) c.rect(m - half + 3, top + i, 1, 1, p[4]);
            if (Math.abs(f - .74) < .06) c.rect(m - half + 1, top + i, half * 2 - 1, 1, p[3]);
        }
    }

    private CastArt() {}
}
