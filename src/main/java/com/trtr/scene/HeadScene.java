package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

/** 旋在设备上的测头、贴着阀的执行机构：左边一只圆表盘，右边看得见它送出去的是什么、拨着的是什么。 */
public final class HeadScene {
    public static final int DIAL_X = 78, DIAL_Y = 66, DIAL_R = 46, SIDE = 142, SIDE_W = 182;
    public static final int LINE_Y = 12, QUANTITY_Y = 44, RANGE_Y = 66, LEVER_Y = 104, LEVER_X = 176, LEVER_W = 108;

    public enum Kind { CURRENT, IMPULSE, ACTUATOR }

    /**
     * @param needle    指针；读不到是 NaN
     * @param red       红针：信号要的开度；没有是 NaN
     * @param milliamps 线上的电流
     * @param lever     横杆在第几档，没有横杆的是 −1
     * @param closed    触点合着；执行机构是正在走
     * @param broken    测头坏了
     */
    public record View(Kind kind, double needle, double red, double low, double high, double milliamps, int lever, boolean closed, boolean broken) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        dial(c, DIAL_X, DIAL_Y, DIAL_R, v.low, v.high, v.broken ? 1.04 : v.needle, v.red);
        if (v.broken) for (int[] k : new int[][] {{-30, -28, 8, 4}, {8, 4, 34, 18}, {8, 4, 0, 38}, {-8, -7, 20, -34}}) c.line(DIAL_X + k[0], DIAL_Y + k[1], DIAL_X + k[2], DIAL_Y + k[3], 0x8f8878);
        switch (v.kind) {
            case CURRENT -> current(c, v, t);
            case IMPULSE -> impulse(c, v, t);
            case ACTUATOR -> valve(c, v, t);
        }
        if (v.kind != Kind.ACTUATOR) {
            plate(c, SIDE, QUANTITY_Y, SIDE_W, 17);
            plate(c, SIDE, RANGE_Y, SIDE_W, 17);
        }
        if (v.lever >= 0) lever(c, v);
    }

    /** 线上的毫安表：绿的一段是好的读数，两头之外是毛病。 */
    private static void current(SceneCanvas c, View v, double t) {
        window(c, SIDE, LINE_Y, SIDE_W, 26, CARD);
        double span = SIDE_W - 20, x0 = SIDE + 10;
        c.rect(x0 + span * 4 / 24, LINE_Y + 20, span * 16 / 24, 2, 0x6fae6a);
        c.rect(x0 + span * 21 / 24, LINE_Y + 20, span * 3 / 24, 2, 0xd24a36);
        for (int k = 0; k <= 24; k++) c.rect(x0 + span * k / 24, LINE_Y + 13, 1, k % 4 == 0 ? 6 : 3, INK);
        for (int k = 0; k <= 24; k += 4) digits(c, String.valueOf(k), x0 + span * k / 24 - width(String.valueOf(k)) / 2.0, LINE_Y + 5, INK);
        double at = x0 + span * Math.clamp(v.milliamps, 0, 24.5) / 24;
        c.line(at, LINE_Y + 9, at, LINE_Y + 21, NEEDLE, 2);
        wire(c, t, v.milliamps > .5);
    }

    private static void wire(SceneCanvas c, double t, boolean live) {
        c.line(SIDE + 4, LEVER_Y + 12, SIDE + SIDE_W - 2, LEVER_Y + 12, 0xb8433a, 2);
        c.line(SIDE + 4, LEVER_Y + 17, SIDE + SIDE_W - 2, LEVER_Y + 17, 0x2f3a46, 2);
        face(c, SIDE, LEVER_Y + 8, 8, 15, Pal.BRASS, 1);
        if (live) for (int k = 0; k < 7; k++) {
            double s = (t * 26 + k * 25) % (SIDE_W - 12);
            c.rect(SIDE + SIDE_W - 4 - s, LEVER_Y + 12, 3, 2, 0xffd98a);
            c.rect(SIDE + 9 + s, LEVER_Y + 17, 3, 2, 0xffd98a);
        }
    }

    private static void impulse(SceneCanvas c, View v, double t) {
        window(c, SIDE, LINE_Y, 60, 26, 0x23282b);
        contact(c, SIDE + 9, LINE_Y + 4, v.closed, 0);
        window(c, SIDE + 64, LINE_Y, SIDE_W - 64, 26, CARD);
        for (int k = 0; k < 12; k++) { // the going train: pegs on a wheel seen from the side
            double s = (k * 10 + t * 4) % 120;
            if (s < 108) c.rect(SIDE + 70 + s, LINE_Y + (v.lever == 1 ? 7 : k % 3 == 0 ? 7 : 16), v.lever == 1 ? 1 : 7, v.lever == 1 ? 12 : 3, INK);
        }
        lamp(c, SIDE + 166, LEVER_Y + 26, 2, 0xffc24a, v.closed);
    }

    /** 一截剖开的管子和闸板：红虚线是信号要的开度。 */
    private static void valve(SceneCanvas c, View v, double t) {
        double x = SIDE + 20, y = 52, w = 140, h = 30;
        band(c, x, y - 4, w, 4, Pal.IRON, false);
        band(c, x, y + h, w, 4, Pal.IRON, false);
        c.rect(x, y, w, h, 0x22303a);
        double open = Double.isNaN(v.needle) ? 0 : Math.clamp(v.needle, 0, 1), gate = h * (1 - open);
        if (open > .004) {
            c.rect(x, y + 1, w / 2, h - 1, 0x3d7fb5);
            c.rect(x + w / 2, y + h - h * open, w / 2, h * open, 0x3d7fb5);
            for (int k = 0; k < 9; k++) {
                double s = (t * 60 * (.3 + open) + k * 16) % w;
                c.rect(x + s, y + h - 3 - (k * 7) % Math.max(1, h * (s < w / 2 ? 1 : open) - 3), 5, 1, 0x9fd0ef);
            }
        }
        face(c, x + w / 2 - 4, y - 2, 9, gate + 2, Pal.BRASS, 1);
        face(c, x + w / 2 - 12, y - 14, 25, 9, Pal.IRON, 1);
        for (int k = 0; k < 9; k++) c.rect(x + w / 2 - 2, y - 32 + k * 2, 5, 1, k % 2 == 0 ? 0xabc4ac : 0x376364); // the screw
        face(c, x + w / 2 - 22, y - 40, 45, 10, Pal.BRICKS[1].length > 4 ? Pal.BRICKS[1] : BLACK, 1);
        if (v.closed) c.rect(x + w / 2 - 20 + (t * 30) % 38, y - 38, 3, 6, 0xffd98a);
        if (!Double.isNaN(v.red)) c.dots(x + w / 2 - 14, y + h * (1 - v.red), x + w / 2 + 16, y + h * (1 - v.red), 0xff7a62, 2);
    }

    private static void lever(SceneCanvas c, View v) {
        int stops = v.kind == Kind.ACTUATOR ? 3 : 2;
        slide(c, LEVER_X, LEVER_Y + 18, LEVER_W, stops, v.lever);
        for (int k = 0; k < stops; k++) {
            double s = stop(LEVER_X, LEVER_W, stops, k), y = LEVER_Y + 2;
            int colour = k == v.lever ? 0xf3efe2 : Pal.mix(ENAMEL[2], ENAMEL[0], .45);
            if (v.kind == Kind.IMPULSE) {
                if (k == 0) c.rect(s - 6, y + 4, 12, 3, colour); else for (int i = -6; i <= 6; i += 3) c.rect(s + i, y + 1, 1, 9, colour);
                continue;
            }
            // a cut wire over what the gate does then: stays, shuts, opens
            c.rect(s - 8, y - 4, 6, 1, colour);
            c.rect(s + 3, y - 4, 6, 1, colour);
            c.rect(s - 2, y - 6, 1, 2, colour);
            c.rect(s + 1, y - 3, 1, 2, colour);
            c.rect(s - 7, y + 1, 15, 1, colour);
            c.rect(s - 7, y + 11, 15, 1, colour);
            c.rect(s - 1, y + 2, 3, k == 0 ? 5 : k == 1 ? 9 : 1, colour);
        }
    }

    private HeadScene() {}
}
