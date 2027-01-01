package com.trtr.scene;

import java.util.BitSet;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.crafting.MoldClay;

/**
 * 每种浇铸形状长什么样，按 {@code CastShape.key()} 取。刻范的轮廓、样式栏的小图和范里的型腔都是这一份画法，
 * 所以看着什么就刮成什么。只用 JDK：服务端判定也用这里的轮廓。
 */
public final class MoldArt {
    /** 在框里居中画一件；w、h 是像素。 */
    @FunctionalInterface
    private interface Drawing {
        void draw(SceneCanvas c, double x, double y, double w, double h, int[] p);
    }

    private static final Map<String, Drawing> DRAWINGS = Map.of(
            "ingot", (c, x, y, w, h, p) -> {
                double k = Math.min(h * .46, w * .1 + 2);
                SceneArt.bar(c, x + Math.round(w * .17), y + h / 2 - k, Math.round(w * .66), k * 2, p);
            },
            "sword", (c, x, y, w, h, p) -> SceneArt.blade(c, x, y + Math.round(h / 2), w, Math.round(Math.min(h * .36, w * .06 + 3)), p),
            // a flat axe: the poll to the left, the edge flaring out to the right
            "axe", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 104, 66, p,
                    -52, -13, -10, -15, 14, -24, 30, -33, 44, -31, 50, -14, 52, 0, 50, 14, 44, 31, 30, 33, 14, 24, -10, 15, -52, 13),
            // a crescent, thickest at the eye for the haft
            "pickaxe", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 136, 44, p,
                    -68, 20, -60, 4, -42, -10, -16, -19, 16, -19, 42, -10, 60, 4, 68, 20, 58, 21, 40, 9, 17, 3, 14, 12, -14, 12, -17, 3, -40, 9, -58, 21),
            // the socket to the left, the point to the right
            "shovel", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 136, 52, p,
                    -68, -7, -30, -7, -24, -24, 20, -24, 46, -15, 68, 0, 46, 15, 20, 24, -24, 24, -30, 7, -68, 7),
            "hoe", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 124, 62, p,
                    -50, -31, 56, -31, 62, -25, 62, -13, 56, -7, -14, -7, -25, 4, -32, 31, -62, 31, -60, -20),
            // a straight back, a belly below and a short tang
            "knife", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 136, 34, p,
                    -68, -7, -28, -7, -28, -17, 44, -17, 68, -8, 52, 6, 22, 16, -28, 17, -28, 6, -68, 6),
            "plate", (c, x, y, w, h, p) -> piece(c, x, y, w, h, 88, 68, p,
                    -36, -34, 36, -34, 44, -26, 44, 8, 30, 26, 14, 34, -14, 34, -30, 26, -44, 8, -44, -26));

    private static final Map<String, BitSet> OUTLINES = new ConcurrentHashMap<>();

    /** 有没有画过这种形状。没有的刻不了。 */
    public static boolean knows(String shape) {
        return DRAWINGS.containsKey(shape);
    }

    public static void draw(SceneCanvas c, String shape, double x, double y, double w, double h, int[] p) {
        Drawing drawing = DRAWINGS.get(shape);
        if (drawing != null) drawing.draw(c, x, y, w, h, p);
    }

    /** 泥面上的轮廓：照原样画大，每格四个像素里盖住两个就算在里面。返回的是共用的一份，不要改。 */
    public static BitSet outline(String shape) {
        return OUTLINES.computeIfAbsent(shape, key -> {
            SceneCanvas c = new SceneCanvas(MoldClay.WIDTH * 2, MoldClay.HEIGHT * 2);
            draw(c, key, 10, 5, c.width - 20, c.height - 10, Pal.CAVITY);
            BitSet inside = new BitSet();
            for (int y = 0; y < MoldClay.HEIGHT; y++) {
                for (int x = 0; x < MoldClay.WIDTH; x++) {
                    int painted = 0;
                    for (int i = 0; i < 4; i++) if (c.pixels[(y * 2 + i / 2) * c.width + x * 2 + i % 2] != 0) painted++;
                    if (painted >= 2) inside.set(y * MoldClay.WIDTH + x);
                }
            }
            return inside;
        });
    }

    /** 一块厚片：顶点顺时针，以中心为原点，原大 wide×high，缩放到框里。朝左上的边亮，朝右下的边暗。 */
    private static void piece(SceneCanvas c, double x, double y, double w, double h, double wide, double high, int[] p, double... corners) {
        double scale = Math.min((w - 2) / wide, (h - 2) / high), cx = x + w / 2, cy = y + h / 2;
        double[] at = new double[corners.length];
        for (int i = 0; i < at.length; i += 2) {
            at[i] = Math.round(cx + corners[i] * scale);
            at[i + 1] = Math.round(cy + corners[i + 1] * scale);
        }
        for (int[] edge : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) {
            c.push();
            c.translate(edge[0], edge[1]);
            c.poly(p[0], at);
            c.pop();
        }
        c.poly(p[2], at);
        for (int i = 0; i < at.length; i += 2) {
            int j = (i + 2) % at.length;
            double dx = at[j] - at[i], dy = at[j + 1] - at[i + 1];
            c.line(at[i], at[i + 1], at[j], at[j + 1], dx - dy > 0 ? p[4] : p[1]);
        }
    }

    private MoldArt() {}
}
