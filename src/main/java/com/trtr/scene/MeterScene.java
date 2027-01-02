package com.trtr.scene;

import static com.trtr.scene.Pal.mix;
import static com.trtr.scene.PanelArt.*;

/** 屏装表头拉近了看：一大条扇形刻度、一根针、两只拖得动的红针，右边是报警灯、铭牌、两块牌子。 */
public final class MeterScene {
    public static final int PIVOT_X = 110, PIVOT_Y = 128, RADIUS = 106, SIDE = 212, SIDE_W = 112;
    public static final int LAMP_Y = 24, PLATE_Y = 44, READ_Y = 68, QUANTITY_Y = 94, RANGE_Y = 118;
    /** 扇形从左到右一百度。 */
    private static final double SWEEP = Math.toRadians(100);

    /**
     * @param needle 指针在几成；没有电是 NaN
     * @param low    下限的红针；0 是拨到头，不管
     * @param high   上限的红针；1 是拨到头
     * @param look   报警灯：0 灭、1 亮、2 闪
     */
    public record View(double needle, double low, double high, double from, double to, int look, boolean powered) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        sector(c, v.from, v.to);
        // what lies past either pointer is the alarm's
        if (v.low > 0) band(c, 0, v.low, 0xd24a36);
        if (v.high < 1) band(c, v.high, 1, 0xd24a36);
        pointer(c, v.low, true, v.low > 0 ? 0xd24a36 : 0xb98f84);
        pointer(c, v.high, false, v.high < 1 ? 0xd24a36 : 0xb98f84);
        needle(c, v.needle);
        lamp(c, SIDE + SIDE_W / 2.0, LAMP_Y, 7, 0xff5c46, v.powered && (v.look == 1 || v.look == 2 && Math.floor(t * 3) % 2 == 0));
        plate(c, SIDE, PLATE_Y, SIDE_W, 17);
        window(c, SIDE, READ_Y, SIDE_W, 17, DARK);
        plate(c, SIDE, QUANTITY_Y, SIDE_W, 17);
        plate(c, SIDE, RANGE_Y, SIDE_W, 17);
    }

    /** 扇形的刻度盘，头尾和四分处写数。 */
    static void sector(SceneCanvas c, double from, double to) {
        window(c, 16, 10, 188, 130, CARD);
        for (int k = 0; k <= 50; k++) {
            double a = angle(k / 50.0), in = RADIUS - (k % 10 == 0 ? 10 : k % 5 == 0 ? 7 : 4);
            c.line(x(a, in), y(a, in), x(a, RADIUS), y(a, RADIUS), INK);
        }
        for (int k = 0; k <= 4; k++) {
            String text = engraved(from + (to - from) * k / 4);
            double a = angle(k / 4.0);
            digits(c, text, x(a, RADIUS - 18) - width(text) / 2.0, y(a, RADIUS - 18) - 2, INK);
        }
    }

    /** 刻度外沿从几成到几成描一道色。 */
    static void band(SceneCanvas c, double from, double to, int rgb) {
        for (int k = 0; k <= 200; k++) {
            double f = k / 200.0;
            if (f < from || f > to) continue;
            c.rect(x(angle(f), RADIUS + 2), y(angle(f), RADIUS + 2), 1, 2, rgb);
        }
    }

    static void needle(SceneCanvas c, double at) {
        double a = angle(Double.isNaN(at) ? -.05 : Math.clamp(at, -.05, 1.05));
        c.line(x(a, 0), y(a, 0), x(a, RADIUS - 6), y(a, RADIUS - 6), 0x1d1b1e, 2);
        c.oval(PIVOT_X, PIVOT_Y, 12, 9, BLACK[1]);
        c.oval(PIVOT_X, PIVOT_Y - 1, 11, 8, BLACK[2]);
        SceneArt.pin(c, PIVOT_X, PIVOT_Y - 1, Pal.BRASS, 2);
    }

    /** 拨得动的指针；low 的那只往左偏着站，免得两只叠在一起分不清。 */
    static void pointer(SceneCanvas c, double at, boolean low, int colour) {
        double a = angle(at), side = low ? -.05 : .05;
        c.poly(mix(colour, 0x000000, .55), x(a, RADIUS - 14), y(a, RADIUS - 14), x(a + side * .2, RADIUS + 9), y(a + side * .2, RADIUS + 9), x(a + side * 2, RADIUS + 9), y(a + side * 2, RADIUS + 9));
        c.poly(colour, x(a, RADIUS - 12), y(a, RADIUS - 12), x(a + side * .4, RADIUS + 8), y(a + side * .4, RADIUS + 8), x(a + side * 1.7, RADIUS + 8), y(a + side * 1.7, RADIUS + 8));
    }

    private static double angle(double fraction) {
        return (fraction - .5) * SWEEP;
    }

    private static double x(double a, double r) {
        return PIVOT_X + Math.sin(a) * r;
    }

    private static double y(double a, double r) {
        return PIVOT_Y - Math.cos(a) * r;
    }

    /** 鼠标在扇形的几成。 */
    public static double at(double mouseX, double mouseY) {
        return Math.clamp(Math.atan2(mouseX - PIVOT_X, PIVOT_Y - mouseY) / SWEEP + .5, 0, 1);
    }

    private MeterScene() {}
}
