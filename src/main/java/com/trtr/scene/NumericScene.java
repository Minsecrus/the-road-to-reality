package com.trtr.scene;

import static com.trtr.scene.Pal.BRASS;
import static com.trtr.scene.Pal.STEEL;
import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

/** 数控柜的柜面：左边走着纸带，下面插着存储板；中间一行一段要做的活；右边六只按钮、刀补的拨轮和几盏灯。 */
public final class NumericScene {
    public static final int TAPE_X = 16, TAPE_Y = 11, TAPE_W = 76, TAPE_H = 40, MEMORY_Y = 55, MEMORY_H = 24, SWITCH_X = 18, SWITCH_Y = 84;
    public static final int LAMP_X = 44, LAMP_Y = 90, LAMP_DX = 13, SHOWN_X = 16, SHOWN_Y = 108, SHOWN_W = 40, WHEEL_X = 76, WHEEL_Y = 124, WHEEL_R = 11;
    public static final int LIST_X = 98, LIST_Y = 9, LIST_W = 142, ROW = 19, ROWS = 7, ICON_X = 118, NAME_X = 137, NAME_W = 62, COUNT_X = 201, COUNT_W = 36;
    public static final int KEY_X = 247, KEY_Y = 9, KEY_W = 38, KEY_H = 42, KEY_DY = 46;
    /** 按钮的次序：回零、对刀、空走、量丝杠、开始、停。 */
    public static final int KEYS = 6;

    /**
     * @param rows    几段；没有带子也没有存着的是 −1
     * @param from    从第几段画起
     * @param at      正做着第几段
     * @param more    还添得下一段
     * @param tape    插着纸带；worn 是磨了几成
     * @param lamps   回过零、对过刀、有刀、有毛病
     * @param offset  刀补拨轮转到几成
     */
    public record View(int rows, int from, int at, boolean more, boolean tape, double worn, boolean memory, double cell, boolean running, boolean powered, boolean on, boolean[] lamps,
            boolean surveyed, double offset, int pressed) {}

    public static int keyX(int k) {
        return KEY_X + k % 2 * (KEY_W + 1);
    }

    public static int keyY(int k) {
        return KEY_Y + k / 2 * KEY_DY;
    }

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        tape(c, v, t);
        ProgramScene.memory(c, TAPE_X, MEMORY_Y, TAPE_W, MEMORY_H, v.memory, v.cell, v.powered);
        toggle(c, SWITCH_X, SWITCH_Y, v.on);
        int[] colours = {0x6fe08e, 0x6fe08e, 0x6fe08e, 0xff5a3c};
        for (int k = 0; k < 4; k++) lamp(c, LAMP_X + k * LAMP_DX, LAMP_Y, 2, colours[k], v.powered && v.lamps[k]);
        mark(c, LAMP_X, LAMP_Y + 7, 0);
        mark(c, LAMP_X + LAMP_DX, LAMP_Y + 7, 1);
        mark(c, LAMP_X + 2 * LAMP_DX, LAMP_Y + 7, 2);
        mark(c, LAMP_X + 3 * LAMP_DX, LAMP_Y + 7, 3);
        window(c, SHOWN_X, SHOWN_Y, SHOWN_W, 15, DARK);
        knob(c, WHEEL_X, WHEEL_Y, WHEEL_R, v.offset);
        // what the wheel does: the tip of the tool and how deep it goes
        c.rect(SHOWN_X + 4, SHOWN_Y + 27, 30, 5, STEEL[3]);
        c.rect(SHOWN_X + 4, SHOWN_Y + 27, 30, 1, STEEL[4]);
        double tip = SHOWN_Y + 27 - (v.offset - .5) * 12;
        c.poly(BRASS[3], SHOWN_X + 14, tip - 8, SHOWN_X + 24, tip - 8, SHOWN_X + 19, tip);
        c.poly(BRASS[1], SHOWN_X + 20, tip - 8, SHOWN_X + 24, tip - 8, SHOWN_X + 19, tip);

        window(c, LIST_X, LIST_Y - 2, LIST_W, ROW * ROWS + 6, 0x2b2723);
        for (int k = 0; k < ROWS; k++) {
            int y = LIST_Y + 1 + k * ROW, row = v.from + k;
            if (k % 2 == 0) c.rect(LIST_X + 2, y, LIST_W - 4, ROW, 0x322e29);
            if (v.rows >= 0 && row == v.rows && v.more) c.dotBox(LIST_X + 5, y + 2, LIST_W - 12, ROW - 5, 0x8f7f5c);
            if (row >= v.rows) continue;
            boolean now = row == v.at;
            if (now) c.rect(LIST_X + 2, y, LIST_W - 4, ROW, v.running ? 0x5a4b2a : 0x3f3a30);
            if (now && v.running && v.powered) lamp(c, LIST_X + 7, y + 9, 1, 0xffc24a, true); else c.oval(LIST_X + 7, y + 9, 1, 1, 0x5c4a2c);
            digits(c, String.valueOf(row + 1), LIST_X + 12, y + 7, now ? 0xffe9b0 : 0xbfb39a);
            c.rect(ICON_X - 1, y + 1, 18, 17, 0x1d1b19);
            c.rect(COUNT_X, y + 4, COUNT_W, 11, 0x17181b);
        }
        for (int k = 0; k < KEYS; k++) key(c, keyX(k), keyY(k), k, v.pressed == k, k == 4 ? v.running : k == 3 && v.surveyed, t);
    }

    /** 一条纸带从左边的盘走过读带头，到右边的盘；做着活的时候一格一格走。 */
    private static void tape(SceneCanvas c, View v, double t) {
        window(c, TAPE_X, TAPE_Y, TAPE_W, TAPE_H, 0x1a1d20);
        for (int x : new int[] {TAPE_X + 15, TAPE_X + TAPE_W - 16}) {
            c.oval(x, TAPE_Y + 14, 10, 10, BLACK[1]);
            if (v.tape) {
                c.oval(x, TAPE_Y + 14, 9, 9, 0xd8cfae);
                for (int r = 4; r < 9; r += 2) c.oval(x, TAPE_Y + 14, r, r, r % 4 == 0 ? 0xc7bd99 : 0xe0d8ba);
            }
            c.oval(x, TAPE_Y + 14, 3, 3, BRASS[2]);
            c.rect(x, TAPE_Y + 14, 1, 1, BRASS[0]);
        }
        int y = TAPE_Y + 26;
        SceneArt.face(c, TAPE_X + 28, y - 4, 20, 14, STEEL, 1);
        if (!v.tape) {
            c.dotBox(TAPE_X + 6, y, TAPE_W - 13, 8, Pal.HINT);
            return;
        }
        int card = mix(0xe8dfc0, 0x9c8e6c, Math.clamp(v.worn, 0, 1));
        c.rect(TAPE_X + 5, y - 1, TAPE_W - 10, 10, card);
        double shift = v.running && v.powered ? Math.floor(t * 8) % 32 : 0;
        c.push();
        c.clip(TAPE_X + 5, y - 1, TAPE_W - 10, 10);
        for (int k = 0; k < 28; k++) {
            int bits = (k * 37 + 11) * 73 >> 3;
            double x = TAPE_X + 6 + k * 3 - shift;
            c.rect(x, y + 4, 1, 1, 0x3a342a);
            for (int row = 0; row < 4; row++) if ((bits >> row & 1) != 0) c.rect(x, y + (row < 2 ? row * 2 : 2 + row * 2), 1, 1, 0x3a342a);
        }
        if (v.worn > .5) for (int k = 0; k < 6; k++) c.rect(TAPE_X + 9 + k * 11, y + (k % 2 == 0 ? -1 : 8), 3, 1, 0x1a1d20); // frayed along the edges
        c.pop();
        c.rect(TAPE_X + 37, y - 3, 2, 13, 0x8fd3e8);
    }

    private static int mix(int a, int b, double f) {
        return Pal.mix(a, b, f);
    }

    /** 灯下面的小记号：零点、刀尖、刀、毛病。 */
    private static void mark(SceneCanvas c, int x, int y, int what) {
        int p = ENAMEL[0];
        switch (what) {
            case 0 -> cross(c, x, y, 3, p);
            case 1 -> {
                c.poly(p, x - 2, y - 2, x + 3, y - 2, x, y + 2);
                c.rect(x - 3, y + 3, 7, 1, p);
            }
            case 2 -> {
                c.rect(x - 1, y - 3, 3, 4, p);
                c.poly(p, x - 1, y + 1, x + 2, y + 1, x, y + 4);
            }
            default -> {
                c.rect(x, y - 3, 1, 4, p);
                c.rect(x, y + 2, 1, 1, p);
            }
        }
    }

    private static void cross(SceneCanvas c, double x, double y, int r, int p) {
        c.rect(x - r, y, 2 * r + 1, 1, p);
        c.rect(x, y - r, 1, 2 * r + 1, p);
    }

    private static void key(SceneCanvas c, int x, int y, int what, boolean pressed, boolean lit, double t) {
        int d = pressed ? 1 : 0;
        c.rect(x + 1, y + 2, KEY_W - 2, KEY_H - 2, ENAMEL[0]);
        int[] cap = what == 4 ? new int[] {0x15301f, 0x2b5a3c, 0x3d7a52, 0x58a171, 0x9fd8b0} : what == 5 ? new int[] {0x3a1310, 0x74241c, 0x9c3528, 0xc4513f, 0xe99a88} : BLACK;
        face(c, x + 1, y + 1 + d, KEY_W - 3, KEY_H - 4, cap, 1);
        int p = 0xf3efe2, cx = x + KEY_W / 2 - 1, cy = y + KEY_H / 2 - 1 + d;
        if (lit) c.glow(cx, cy, 20, what == 4 ? 0x9fffb8 : 0xffd070, .35);
        switch (what) {
            case 0 -> { // home: the ways, and the slide run back against its stop
                c.rect(cx - 12, cy + 8, 25, 2, p);
                c.rect(cx - 12, cy - 9, 2, 17, p);
                c.rect(cx - 2, cy + 1, 9, 7, p);
                c.poly(p, cx - 9, cy - 3, cx - 4, cy - 7, cx - 4, cy + 1);
                c.rect(cx - 4, cy - 4, 14, 2, p);
            }
            case 1 -> { // touch: the tool's tip brought down on a feeler
                c.poly(p, cx - 4, cy - 11, cx + 5, cy - 11, cx, cy + 2);
                c.rect(cx - 11, cy + 4, 23, 1, 0xffd070);
                c.rect(cx - 9, cy + 6, 19, 6, p);
            }
            case 2 -> { // dry run: the path in the air
                int[] xs = {-12, -5, -5, 4, 4, 12}, ys = {5, 5, -5, -5, 2, 2};
                for (int k = 0; k + 1 < xs.length; k++) for (int s = 0; s < 12; s++) {
                    if (s % 3 == 2) continue;
                    c.rect(cx + xs[k] + (xs[k + 1] - xs[k]) * s / 12.0, cy + ys[k] + (ys[k + 1] - ys[k]) * s / 12.0, 1, 1, p);
                }
                c.rect(cx - 12, cy + 10, 25, 1, Pal.mix(p, cap[2], .5));
            }
            case 3 -> { // the screw under a rule
                for (int k = 0; k < 8; k++) c.line(cx - 12 + k * 3, cy + 6, cx - 10 + k * 3, cy, p);
                c.rect(cx - 13, cy - 8, 26, 1, p);
                for (int k = 0; k < 7; k++) c.rect(cx - 12 + k * 4, cy - 7, 1, k % 3 == 0 ? 4 : 2, p);
            }
            case 4 -> c.poly(p, cx - 6, cy - 9, cx + 9, cy, cx - 6, cy + 9);
            default -> c.rect(cx - 7, cy - 7, 15, 15, p);
        }
    }

    private NumericScene() {}
}
