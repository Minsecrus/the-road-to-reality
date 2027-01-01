package com.trtr.scene;

import static com.trtr.scene.Pal.*;

import java.util.Map;

/**
 * 仪表面板的画法：搪瓷柜面、带框的窗、刻度盘和指针、旋钮、扳手、信号灯、记录纸。各种表共用，控制屏上的小表头也照这一套的比例画。
 * 只用 JDK。角度都从正上方起顺时针算；分数 0～1 是刻度的头和尾。
 */
public final class PanelArt {
    /** 仪表厂常用的灰绿搪瓷，从暗到亮。 */
    public static final int[] ENAMEL = {0x1f2b27, 0x3b4d45, 0x5d756a, 0x718a7e, 0x96ac9f};
    public static final int[] BLACK = {0x111216, 0x24262c, 0x383b43, 0x565a64, 0x8b909c};
    public static final int CARD = 0xf4eedb, INK = 0x3a3533, NEEDLE = 0xb03428, RULE = 0xc6d6bd, PEN = 0x2b3f8c, OPENING = 0xc08a2a, GREEN = 0x6fe08e, DARK = 0x14231a;
    /** 旋钮和圆表盘转得到的范围：左下到右下四分之三圈。 */
    public static final double TURN = Math.toRadians(270);

    private static final Map<Character, int[]> DIGITS = Map.ofEntries(
            Map.entry('0', new int[] {7, 5, 5, 5, 7}), Map.entry('1', new int[] {2, 6, 2, 2, 7}), Map.entry('2', new int[] {7, 1, 7, 4, 7}),
            Map.entry('3', new int[] {7, 1, 3, 1, 7}), Map.entry('4', new int[] {5, 5, 7, 1, 1}), Map.entry('5', new int[] {7, 4, 7, 1, 7}),
            Map.entry('6', new int[] {7, 4, 7, 5, 7}), Map.entry('7', new int[] {7, 1, 2, 2, 2}), Map.entry('8', new int[] {7, 5, 7, 5, 7}),
            Map.entry('9', new int[] {7, 5, 7, 1, 7}), Map.entry('.', new int[] {0, 0, 0, 0, 2}), Map.entry('-', new int[] {0, 0, 7, 0, 0}),
            Map.entry('k', new int[] {4, 5, 6, 5, 5}), Map.entry('M', new int[] {5, 7, 7, 5, 5}), Map.entry('G', new int[] {7, 4, 5, 5, 7}));

    /** 刻在表盘上的小字：三乘五的数字。返回宽度。 */
    public static int digits(SceneCanvas c, String text, double x, double y, int rgb) {
        int at = 0;
        for (char letter : text.toCharArray()) {
            int[] rows = DIGITS.get(letter);
            if (rows == null) continue;
            for (int row = 0; row < 5; row++) for (int bit = 0; bit < 3; bit++) if ((rows[row] >> 2 - bit & 1) != 0) c.rect(x + at + bit, y + row, 1, 1, rgb);
            at += letter == '.' ? 3 : 4;
        }
        return at - 1;
    }

    public static int width(String text) {
        int at = 0;
        for (char letter : text.toCharArray()) if (DIGITS.containsKey(letter)) at += letter == '.' ? 3 : 4;
        return at - 1;
    }

    /** 刻度上写得下的写法：上千写 k，上百万写 M。 */
    public static String engraved(double value) {
        double size = Math.abs(value);
        String end = size >= 1e9 ? "G" : size >= 1e6 ? "M" : size >= 1e4 ? "k" : "";
        double shown = value / (size >= 1e9 ? 1e9 : size >= 1e6 ? 1e6 : size >= 1e4 ? 1e3 : 1);
        String text = Math.abs(shown - Math.rint(shown)) < 1e-9 ? String.valueOf(Math.round(shown)) : String.format(java.util.Locale.ROOT, Math.abs(shown) < 1 ? "%.2f" : "%.1f", shown);
        return text + end;
    }

    // ---- 柜面

    /** 一面灰绿柜子占满画面，四角螺钉；上沿有顶灯照下来的亮。 */
    public static void cabinet(SceneCanvas c) {
        c.seed(77);
        c.rect(0, 0, c.width, c.height, 0x1a1c1f);
        c.rect(0, 0, c.width, 3, 0x2c2f33);
        for (int x = -20; x < c.width; x += 60) c.rect(x, 0, 1, c.height, 0x121416);
        SceneArt.face(c, 6, 2, c.width - 12, c.height - 4, ENAMEL, 3);
        for (int i = 0; i < 130; i++) c.rect(c.random(10, c.width - 24), c.random(6, c.height - 8), c.random(3, 15), 1, c.pick(0x5a7166, 0x617a6e, 0x586f64));
        for (int x : new int[] {11, c.width - 12}) for (int y : new int[] {8, c.height - 9}) SceneArt.pin(c, x, y, IRON, 1);
    }

    /** 嵌进柜面的窗：四边压一圈，里面凹下去，返回时里面还是底色 rgb。 */
    public static void window(SceneCanvas c, double x, double y, double w, double h, int rgb) {
        c.rect(x - 1, y - 1, w + 2, h + 2, ENAMEL[0]);
        c.rect(x, y, w, h, BLACK[2]);
        c.rect(x, y, w, 1, BLACK[1]);
        c.rect(x, y + h - 1, w, 1, BLACK[4]);
        c.rect(x + w - 1, y, 1, h, BLACK[3]);
        c.rect(x + 2, y + 2, w - 4, h - 4, rgb);
        c.faded(.35, () -> {
            c.rect(x + 2, y + 2, w - 4, 1, 0x000000);
            c.rect(x + 2, y + 2, 1, h - 4, 0x000000);
        });
    }

    /** 一条铭牌：铜边白底，字由界面写上去。 */
    public static void plate(SceneCanvas c, double x, double y, double w, double h) {
        SceneArt.face(c, x, y, w, h, BRASS, 1);
        c.rect(x + 2, y + 2, w - 4, h - 4, CARD);
        c.rect(x + 2, y + 2, w - 4, 1, 0xd9d1b8);
    }

    // ---- 记录纸

    /** 纸和格线；shift 是纸走过去的像素，格线跟着走。 */
    public static void paper(SceneCanvas c, double x, double y, double w, double h, double shift, int ruled) {
        c.rect(x, y, w, h, CARD);
        c.push();
        c.clip(x, y, w, h);
        for (double at = w - shift % ruled; at > -ruled; at -= ruled) c.rect(x + at, y, 1, h, RULE);
        for (int k = 1; k < 5; k++) c.rect(x, y + h * k / 5, w, 1, RULE);
        for (double at = w - 2 - shift % 6; at > 0; at -= 6) { // the sprocket holes run with it
            c.rect(x + at, y + 1, 2, 1, 0x8f8878);
            c.rect(x + at, y + h - 2, 2, 1, 0x8f8878);
        }
        c.pop();
    }

    /** 一条 0～100 的线；负数是没读到，留白，不连成掉到底的一条。 */
    public static void curve(SceneCanvas c, double x, double y, double w, double h, byte[] points, int rgb) {
        for (int k = 1; k < points.length; k++) {
            if (points[k] < 0) continue;
            double x1 = x + k * (w - 1) / (points.length - 1), y1 = y + h - 3 - (h - 6) * Math.min(100, points[k]) / 100;
            if (points[k - 1] < 0) {
                c.rect(x1, y1, 1, 1, rgb);
                continue;
            }
            c.line(x + (k - 1) * (w - 1) / (points.length - 1), y + h - 3 - (h - 6) * Math.min(100, points[k - 1]) / 100, x1, y1, rgb);
        }
    }

    // ---- 刻度

    /** 竖着的一条刻度，头尾和正中写数。 */
    public static void rule(SceneCanvas c, double x, double y, double w, double h, double low, double high) {
        window(c, x, y, w, h, CARD);
        for (int k = 0; k <= 20; k++) {
            double at = y + h - 6 - (h - 12) * k / 20;
            c.rect(x + 2, at, k % 10 == 0 ? 6 : k % 2 == 0 ? 4 : 2, 1, INK);
        }
        for (int k = 0; k <= 2; k++) {
            String text = engraved(low + (high - low) * k / 2);
            c.push();
            c.clip(x + 2, y, w - 4, h);
            digits(c, text, x + w - 3 - width(text), y + h - 8 - (h - 12) * k / 2, INK);
            c.pop();
        }
    }

    /** 竖刻度上这个分数在哪一行；和 {@link #rule} 用同一把尺。 */
    public static double ruleY(double y, double h, double fraction) {
        return y + h - 6 - (h - 12) * Math.clamp(fraction, 0, 1);
    }

    /** 反过来：鼠标在这一行，是刻度的几成。 */
    public static double ruleAt(double y, double h, double mouse) {
        return Math.clamp((y + h - 6 - mouse) / (h - 12), 0, 1);
    }

    /** 角度：分数 0 在左下，1 在右下。 */
    public static double angle(double fraction) {
        return (Math.clamp(fraction, -.04, 1.04) - .5) * TURN;
    }

    /** 从圆心看鼠标，是四分之三圈里的几成。落在底下那个缺口里就归近的一头。 */
    public static double turned(double dx, double dy) {
        double a = Math.atan2(dx, -dy);
        return Math.clamp(a / TURN + .5, 0, 1);
    }

    /**
     * 圆表盘。needle 是 NaN 时针垂在零以下；red 是红针（设定、越限），没有给 NaN。
     */
    public static void dial(SceneCanvas c, double x, double y, double r, double low, double high, double needle, double red) {
        c.oval(x, y, r + 3, r + 3, BRASS[0]);
        c.oval(x, y, r + 2, r + 2, BRASS[3]);
        c.oval(x, y + 1, r + 1, r + 1, BRASS[1]);
        c.oval(x, y, r, r, CARD);
        for (int k = 0; k <= 10; k++) {
            double a = angle(k / 10.0), in = r - (k % 5 == 0 ? 6 : 4);
            c.line(x + Math.sin(a) * in, y - Math.cos(a) * in, x + Math.sin(a) * (r - 1), y - Math.cos(a) * (r - 1), INK);
        }
        if (r >= 20) {
            String from = engraved(low), to = engraved(high), middle = engraved((low + high) / 2);
            digits(c, from, x - r * .52, y + r * .42, INK);
            digits(c, to, x + r * .55 - width(to), y + r * .42, INK);
            digits(c, middle, x - width(middle) / 2.0, y - r * .62, INK);
        }
        if (!Double.isNaN(red)) hand(c, x, y, r - 2, red, 0xd24a36, 1);
        hand(c, x, y, r - 3, Double.isNaN(needle) ? -.06 : needle, 0x1d1b1e, r >= 20 ? 2 : 1);
        c.oval(x, y, r >= 20 ? 3 : 1, r >= 20 ? 3 : 1, BLACK[2]);
    }

    private static void hand(SceneCanvas c, double x, double y, double length, double fraction, int rgb, double thick) {
        double a = (Math.clamp(fraction, -.06, 1.04) - .5) * TURN;
        c.line(x - Math.sin(a) * length * .2, y + Math.cos(a) * length * .2, x + Math.sin(a) * length, y - Math.cos(a) * length, rgb, thick);
    }

    // ---- 手动的东西

    /** 胶木旋钮，四周一圈刻度。 */
    public static void knob(SceneCanvas c, double x, double y, double r, double fraction) {
        for (int k = 0; k <= 10; k++) {
            double a = angle(k / 10.0);
            c.line(x + Math.sin(a) * (r + 2), y - Math.cos(a) * (r + 2), x + Math.sin(a) * (r + (k % 5 == 0 ? 5 : 3)), y - Math.cos(a) * (r + (k % 5 == 0 ? 5 : 3)), ENAMEL[0]);
        }
        c.oval(x + 1, y + 2, r, r, ENAMEL[1]);
        c.oval(x, y, r, r, BLACK[0]);
        c.oval(x, y, r - 1, r - 1, BLACK[2]);
        for (int k = 0; k < 12; k++) {
            double a = angle(fraction) + Math.PI * k / 6;
            c.rect(x + Math.sin(a) * (r - 1), y - Math.cos(a) * (r - 1), 1, 1, BLACK[0]);
        }
        c.oval(x - 1, y - 1, r - 4, r - 4, BLACK[3]);
        c.oval(x, y, r - 4, r - 4, BLACK[2]);
        double a = angle(fraction);
        c.line(x + Math.sin(a) * 2, y - Math.cos(a) * 2, x + Math.sin(a) * (r - 1), y - Math.cos(a) * (r - 1), 0xf3efe2, 2);
    }

    /** 扳手开关：往上是合。 */
    public static void toggle(SceneCanvas c, double x, double y, boolean up) {
        SceneArt.face(c, x, y, 14, 20, BLACK, 1);
        c.oval(x + 7, y + 10, 4, 4, STEEL[1]);
        c.oval(x + 7, y + 10, 3, 3, STEEL[3]);
        c.line(x + 6, y + 9, x + 6, up ? y + 2 : y + 16, STEEL[4], 3);
        c.oval(x + 7, up ? y + 2 : y + 17, 2, 2, 0xe6ebe0);
    }

    /** 几档的横杆：at 是停在第几档。 */
    public static void slide(SceneCanvas c, double x, double y, double w, int stops, int at) {
        c.rect(x, y + 3, w, 4, BLACK[0]);
        c.rect(x + 1, y + 4, w - 2, 2, BLACK[1]);
        for (int k = 0; k < stops; k++) c.rect(stop(x, w, stops, k), y, 1, 3, ENAMEL[0]);
        double here = stop(x, w, stops, at);
        SceneArt.face(c, here - 4, y - 1, 9, 12, BLACK, 1);
        c.rect(here, y + 1, 1, 8, 0xf3efe2);
    }

    public static double stop(double x, double w, int stops, int at) {
        return Math.round(x + 5 + (w - 10) * at / Math.max(1, stops - 1));
    }

    /** 离鼠标最近的一档。 */
    public static int stopAt(double x, double w, int stops, double mouse) {
        return (int) Math.clamp(Math.round((mouse - x - 5) / (w - 10) * (stops - 1)), 0, stops - 1);
    }

    /** 信号灯：灭着是暗玻璃，亮着有光晕。 */
    public static void lamp(SceneCanvas c, double x, double y, double r, int rgb, boolean lit) {
        c.oval(x, y, r + 2, r + 2, BRASS[0]);
        c.oval(x, y, r + 1, r + 1, BRASS[3]);
        c.oval(x, y, r, r, lit ? rgb : mix(rgb, 0x141414, .68));
        c.oval(x - r * .3, y - r * .35, Math.max(1, r * .3), Math.max(1, r * .25), lit ? mix(rgb, 0xffffff, .7) : mix(rgb, 0xffffff, .12));
        if (lit) c.glow(x, y, r * 3.2, rgb, .55);
    }

    /** 一对触点：合着、烧蚀了几成。 */
    public static void contact(SceneCanvas c, double x, double y, boolean closed, double wear) {
        double tip = closed ? 0 : -7;
        SceneArt.face(c, x, y + 10, 8, 6, BLACK, 1);
        SceneArt.face(c, x + 34, y + 10, 8, 6, BLACK, 1);
        c.line(x + 4, y + 9, x + 24, y + 8 + tip, COPPER[3], 2);
        c.line(x + 22, y + 13, x + 37, y + 13, COPPER[2], 2);
        int face = mix(0xe8e6dc, 0x17130f, Math.clamp(wear, 0, 1));
        c.rect(x + 22, y + 9 + tip, 5, 2, face);
        c.rect(x + 22, y + 11, 5, 2, face);
        for (int k = 0; k < wear * 6; k++) c.rect(x + 22 + k * 7 % 5, y + 11 + k % 2, 1, 1, 0x0c0a09);
        if (closed && wear > .5) c.glow(x + 24, y + 11, 8, 0xffb257, .5);
    }

    private PanelArt() {}
}
