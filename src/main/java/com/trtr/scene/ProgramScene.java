package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

/**
 * 可编程控制器的柜面：左边插着卡，右边一块插销板。一行是一步：灯、三个销孔、走完的条件、那个数、去第几步；
 * 最右边的线把每一步连到它的下一步，一眼看得出绕成什么圈。
 */
public final class ProgramScene {
    public static final int CARD_X = 16, CARD_Y = 12, CARD_W = 58, CARD_H = 52, PLATE_X = 14, QUANTITY_Y = 70, RANGE_Y = 89, READ_Y = 107, LOW_Y = 123;
    public static final int BOARD_X = 80, BOARD_Y = 9, BOARD_W = 246, ROW = 11, LAMP_X = 87, NUMBER_X = 93, PEG_X = 107, PEG_DX = 12, TEST_X = 145, VALUE_X = 160, VALUE_W = 58, NEXT_X = 224, FLOW_X = 250;

    /** 条件的次序和 {@code ControlRules.Test} 一样：等、高于、低于、左面信号、不等。 */
    public record Row(int pegs, int test, int next) {}

    /**
     * @param rows   空着没有卡是 null
     * @param at     正走着第几步
     * @param more   还添得下一步
     * @param inputs 左面信号有没有
     */
    public record View(List<Row> rows, int at, int outputs, boolean more, boolean input, boolean powered, boolean on) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        window(c, CARD_X, CARD_Y, CARD_W, CARD_H, 0x1a1d20);
        if (v.rows == null) c.dotBox(CARD_X + 9, CARD_Y + 7, CARD_W - 19, CARD_H - 15, Pal.HINT); else card(c);
        plate(c, PLATE_X, QUANTITY_Y, 62, 17);
        plate(c, PLATE_X, RANGE_Y, 62, 17);
        window(c, PLATE_X, READ_Y, 62, 14, DARK);
        toggle(c, PLATE_X + 2, LOW_Y, v.on);
        lamp(c, PLATE_X + 23, LOW_Y + 5, 2, 0xffc24a, v.powered);
        lamp(c, PLATE_X + 52, LOW_Y + 10, 2, 0x6fe08e, v.input);
        c.poly(0xf3efe2, PLATE_X + 38, LOW_Y + 7, PLATE_X + 45, LOW_Y + 10, PLATE_X + 38, LOW_Y + 14);

        window(c, BOARD_X, BOARD_Y - 2, BOARD_W, ROW * 12 + 5, 0x2b2723);
        for (int row = 0; row < 12; row++) {
            int y = BOARD_Y + 1 + row * ROW;
            if (row % 2 == 0) c.rect(BOARD_X + 2, y, BOARD_W - 4, ROW, 0x322e29);
            boolean live = v.rows != null && row < v.rows.size(), fresh = v.rows != null && row == v.rows.size() && v.more;
            if (live && row == v.at) c.rect(BOARD_X + 2, y, BOARD_W - 4, ROW, 0x5a4b2a);
            if (fresh) c.dotBox(NUMBER_X - 2, y + 1, 110, ROW - 3, 0x8f7f5c);
            if (!live) continue;
            Row step = v.rows.get(row);
            if (row == v.at && v.powered) lamp(c, LAMP_X, y + 5, 1, 0xffc24a, true); else c.oval(LAMP_X, y + 5, 1, 1, 0x5c4a2c);
            digits(c, String.valueOf(row + 1), NUMBER_X + 2, y + 3, row == v.at ? 0xffe9b0 : 0xbfb39a);
            for (int peg = 0; peg < 3; peg++) {
                int x = PEG_X + peg * PEG_DX;
                c.oval(x + 4, y + 5, 3, 3, 0x12100e);
                if ((step.pegs >> peg & 1) == 0) continue;
                boolean energised = row == v.at && v.powered;
                c.oval(x + 4, y + 5, 3, 3, Pal.BRASS[1]);
                c.oval(x + 4, y + 4, 2, 2, energised ? 0xffe9a0 : Pal.BRASS[3]);
                if (energised) c.glow(x + 4, y + 5, 9, 0xffd070, .5);
            }
            test(c, TEST_X, y + 1, step.test);
            if (step.test != 4) c.rect(VALUE_X, y + 1, VALUE_W, ROW - 2, 0x17181b);
            c.poly(0xd9c48e, NEXT_X - 2, y + 2, NEXT_X + 3, y + 5, NEXT_X - 2, y + 9);
            digits(c, String.valueOf(step.next + 1), NEXT_X + 7, y + 3, 0xd9c48e);
        }
        if (v.rows != null) flow(c, v, t);
    }

    private static void card(SceneCanvas c) {
        int x = CARD_X + 9, y = CARD_Y + 6;
        face(c, x, y, CARD_W - 18, CARD_H - 12, new int[] {0x14301e, 0x204c30, 0x2e6840, 0x3f8354, 0x7ab38a}, 1);
        for (int row = 0; row < 3; row++) for (int k = 0; k < 4; k++) c.rect(x + 5 + k * 8, y + 5 + row * 8, 6, 5, 0x17181b);
        for (int k = 0; k < 9; k++) c.rect(x + 3 + k * 4, y + CARD_H - 20, 3, 7, 0xe3c05e);
    }

    /** 走完的条件。 */
    private static void test(SceneCanvas c, int x, int y, int test) {
        int p = 0xe8e2d0;
        switch (test) {
            case 0 -> { // an hourglass
                c.rect(x + 1, y, 8, 1, p);
                c.rect(x + 1, y + 8, 8, 1, p);
                c.poly(p, x + 2, y + 1, x + 7, y + 1, x + 5, y + 4, x + 4, y + 4);
                c.poly(0xd9a84e, x + 4, y + 5, x + 5, y + 5, x + 8, y + 8, x + 1, y + 8);
            }
            case 1, 2 -> { // the needle past the mark
                c.rect(x, y + 4, 10, 1, 0xd24a36);
                if (test == 1) c.poly(p, x + 5, y - 1, x + 8, y + 4, x + 1, y + 4); else c.poly(p, x + 1, y + 5, x + 8, y + 5, x + 5, y + 10);
            }
            case 3 -> {
                c.rect(x, y + 4, 5, 2, 0x6fe08e);
                c.poly(0x6fe08e, x + 4, y + 1, x + 9, y + 5, x + 4, y + 9);
            }
            default -> {
                c.poly(p, x, y + 1, x + 4, y + 5, x, y + 9);
                c.poly(p, x + 5, y + 1, x + 9, y + 5, x + 5, y + 9);
            }
        }
    }

    /** 每一步去哪一步：挨着的走直线，跳开的绕出去，跳得远的绕得远。 */
    private static void flow(SceneCanvas c, View v, double t) {
        for (int row = 0; row < v.rows.size(); row++) {
            int next = v.rows.get(row).next;
            double from = BOARD_Y + 6 + row * ROW, to = BOARD_Y + 6 + next * ROW, out = FLOW_X + 8 + (next == row + 1 ? 0 : 6 + Math.min(54, Math.abs(next - row) * 5));
            boolean now = row == v.at && v.powered;
            int colour = now ? 0xffcf6a : next <= row ? 0x8a7350 : 0x6c6250;
            c.line(FLOW_X, from, out, from, colour);
            c.line(out, from, out, to, colour);
            c.line(FLOW_X + 3, to, out, to, colour);
            c.poly(colour, FLOW_X, to, FLOW_X + 4, to - 3, FLOW_X + 4, to + 3);
            if (now) {
                double length = Math.abs(out - FLOW_X) * 2 + Math.abs(to - from), s = t * 30 % length, leg = out - FLOW_X;
                double x = s < leg ? FLOW_X + s : s < leg + Math.abs(to - from) ? out : out - (s - leg - Math.abs(to - from));
                double y = s < leg ? from : s < leg + Math.abs(to - from) ? from + Math.signum(to - from) * (s - leg) : to;
                c.rect(x - 1, y - 1, 3, 3, 0xfff2c3);
            }
        }
    }

    private ProgramScene() {}
}
