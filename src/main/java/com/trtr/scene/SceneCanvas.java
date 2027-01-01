package com.trtr.scene;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;

/**
 * 机器界面的画布：一块像素，和画像素用的几种笔。纯 Java，不碰游戏类，所以不开客户端也能画出来看（SceneSheets）。
 * 坐标、取整和随机数的走法与网页原型一致，原型里的画法可以逐句搬过来。
 */
public final class SceneCanvas {
    public static final int WIDTH = 344, HEIGHT = 150;

    public final int width, height;
    /** 每个像素 0xAARRGGBB。 */
    public final int[] pixels;

    private double shiftX, shiftY, scaleX = 1, scaleY = 1, alpha = 1;
    private int clipLeft, clipTop, clipRight, clipBottom;
    private int seed = 1;

    private record Saved(double shiftX, double shiftY, double scaleX, double scaleY, double alpha, int left, int top, int right, int bottom) {}

    private final Deque<Saved> stack = new ArrayDeque<>();

    public SceneCanvas() {
        this(WIDTH, HEIGHT);
    }

    public SceneCanvas(int width, int height) {
        this.width = width;
        this.height = height;
        this.pixels = new int[width * height];
        clipRight = width;
        clipBottom = height;
    }

    public void clear(int rgb) {
        Arrays.fill(pixels, 0xFF000000 | rgb);
    }

    // ---- 位置、裁剪、透明度

    public void push() {
        stack.push(new Saved(shiftX, shiftY, scaleX, scaleY, alpha, clipLeft, clipTop, clipRight, clipBottom));
    }

    public void pop() {
        Saved saved = stack.pop();
        shiftX = saved.shiftX;
        shiftY = saved.shiftY;
        scaleX = saved.scaleX;
        scaleY = saved.scaleY;
        alpha = saved.alpha;
        clipLeft = saved.left;
        clipTop = saved.top;
        clipRight = saved.right;
        clipBottom = saved.bottom;
    }

    public void translate(double x, double y) {
        shiftX += x * scaleX;
        shiftY += y * scaleY;
    }

    public void scale(double x, double y) {
        scaleX *= x;
        scaleY *= y;
    }

    /** 之后只画得到这一块里面。 */
    public void clip(double x, double y, double w, double h) {
        clipLeft = Math.max(clipLeft, (int) Math.round(shiftX + x * scaleX));
        clipTop = Math.max(clipTop, (int) Math.round(shiftY + y * scaleY));
        clipRight = Math.min(clipRight, (int) Math.round(shiftX + (x + w) * scaleX));
        clipBottom = Math.min(clipBottom, (int) Math.round(shiftY + (y + h) * scaleY));
    }

    /** 半透明地画一段：还缺的东西、预览。 */
    public void faded(double amount, Runnable drawing) {
        push();
        alpha *= Math.clamp(amount, 0, 1);
        drawing.run();
        pop();
    }

    // ---- 随机的斑点：同一个种子每次画出来一样

    public void seed(int value) {
        seed = value;
    }

    public double random() {
        seed = 1664525 * seed + 1013904223;
        return (seed & 0xFFFFFFFFL) / 4294967296.0;
    }

    public int random(double low, double high) {
        return (int) (low + Math.floor(random() * (high - low + 1)));
    }

    public int pick(int... colours) {
        return colours[random(0, colours.length - 1)];
    }

    public int[] pick(int[][] palettes) {
        return palettes[random(0, palettes.length - 1)];
    }

    // ---- 笔

    public void rect(double x, double y, double w, double h, int rgb) {
        double left = Math.round(x), top = Math.round(y), right = left + Math.round(w), bottom = top + Math.round(h);
        int x0 = Math.max(clipLeft, (int) Math.round(shiftX + left * scaleX)), x1 = Math.min(clipRight, (int) Math.round(shiftX + right * scaleX));
        int y0 = Math.max(clipTop, (int) Math.round(shiftY + top * scaleY)), y1 = Math.min(clipBottom, (int) Math.round(shiftY + bottom * scaleY));
        if (x0 >= x1) return;
        for (int row = y0; row < y1; row++) {
            if (alpha >= 0.999) {
                Arrays.fill(pixels, row * width + x0, row * width + x1, 0xFF000000 | rgb);
            } else {
                for (int at = row * width + x0; at < row * width + x1; at++) pixels[at] = 0xFF000000 | Pal.mix(pixels[at], rgb, alpha);
            }
        }
    }

    public void line(double x, double y, double u, double v, int rgb) {
        line(x, y, u, v, rgb, 1);
    }

    public void line(double x, double y, double u, double v, int rgb, double thick) {
        double n = Math.max(Math.max(Math.abs(u - x), Math.abs(v - y)), 1);
        for (int i = 0; i <= n; i++) rect(x + (u - x) * i / n, y + (v - y) * i / n, thick, thick, rgb);
    }

    /** 实心多边形，点按 x0, y0, x1, y1… 给。 */
    public void poly(int rgb, double... p) {
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (int i = 1; i < p.length; i += 2) {
            low = Math.min(low, p[i]);
            high = Math.max(high, p[i]);
        }
        double[] cross = new double[p.length];
        for (long y = Math.round(low); y < high; y++) {
            int n = 0;
            for (int i = 0; i < p.length; i += 2) {
                int j = (i + 2) % p.length;
                double a = p[i + 1], b = p[j + 1];
                if (a <= y && b > y || a > y && b <= y) cross[n++] = p[i] + (y - a) * (p[j] - p[i]) / (b - a);
            }
            Arrays.sort(cross, 0, n);
            for (int i = 0; i + 1 < n; i += 2) rect(cross[i], y, Math.round(cross[i + 1]) - Math.round(cross[i]) + 1, 1, rgb);
        }
    }

    /** 实心椭圆，w、h 是半径。 */
    public void oval(double x, double y, double w, double h, int rgb) {
        for (double dy = -h; dy <= h; dy++) {
            double inside = 1 - dy * dy / ((h + 0.24) * (h + 0.24));
            long dx = Math.round(w * Math.sqrt(Math.max(0, inside)));
            rect(x - dx, y + dy, dx * 2 + 1, 1, rgb);
        }
    }

    /** 一团光：中间亮，往外淡，只会变亮。 */
    public void glow(double x, double y, double radius, int rgb, double amount) {
        int x0 = Math.max(clipLeft, (int) Math.floor(shiftX + (x - radius) * scaleX)), x1 = Math.min(clipRight, (int) Math.ceil(shiftX + (x + radius) * scaleX));
        int y0 = Math.max(clipTop, (int) Math.floor(shiftY + (y - radius) * scaleY)), y1 = Math.min(clipBottom, (int) Math.ceil(shiftY + (y + radius) * scaleY));
        double strength = Math.clamp(amount, 0, 1) * alpha;
        if (strength <= 0) return;
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        for (int row = y0; row < y1; row++) {
            double dy = ((row + 0.5 - shiftY) / scaleY - y) / radius;
            for (int column = x0; column < x1; column++) {
                double dx = ((column + 0.5 - shiftX) / scaleX - x) / radius;
                double near = 1 - Math.sqrt(dx * dx + dy * dy);
                if (near <= 0) continue;
                double s = near * strength;
                int at = row * width + column, old = pixels[at];
                int red = old >> 16 & 255, green = old >> 8 & 255, blue = old & 255;
                red += (int) Math.round(s * r * (255 - red) / 255);
                green += (int) Math.round(s * g * (255 - green) / 255);
                blue += (int) Math.round(s * b * (255 - blue) / 255);
                pixels[at] = 0xFF000000 | red << 16 | green << 8 | blue;
            }
        }
    }

    public void dots(double x, double y, double u, double v, int rgb) {
        dots(x, y, u, v, rgb, 3);
    }

    public void dots(double x, double y, double u, double v, int rgb, int gap) {
        double n = Math.max(Math.max(Math.abs(u - x), Math.abs(v - y)), 1);
        for (int i = 0; i <= n; i += gap) rect(x + (u - x) * i / n, y + (v - y) * i / n, 1, 1, rgb);
    }

    /** 虚线框：这里能放东西，或者还缺一件。 */
    public void dotBox(double x, double y, double w, double h, int rgb) {
        dots(x, y, x + w, y, rgb);
        dots(x, y + h, x + w, y + h, rgb);
        dots(x, y, x, y + h, rgb);
        dots(x + w, y, x + w, y + h, rgb);
    }
}
