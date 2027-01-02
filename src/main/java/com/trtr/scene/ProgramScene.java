package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

/**
 * 可编程控制器的柜面：左边插着卡，右边一块插销板。一行是一步：灯、三个销孔、走完的条件、那个数、去第几步；
 * 最右边的线把每一步连到它的下一步，一眼看得出绕成什么圈。
 */
public final class ProgramScene {
    public static final int CARD_X = 16, CARD_Y = 11, CARD_W = 58, CARD_H = 30, BOARD_SLOT_Y = 43, BOARD_SLOT_H = 24, PLATE_X = 14, QUANTITY_Y = 70, RANGE_Y = 89, READ_Y = 107, LOW_Y = 123;
    public static final int BOARD_X = 80, BOARD_Y = 9, BOARD_W = 246, ROW = 11, LAMP_X = 87, NUMBER_X = 93, PEG_X = 107, PEG_DX = 12, TEST_X = 145, VALUE_X = 160, VALUE_W = 58, NEXT_X = 224, OP_X = 246, OP_W = 32, FLOW_X = 284;

    /**
     * 条件的次序和 {@code ControlRules.Test} 一样：等、高于、低于、左面信号、不等、数够了。
     *
     * @param op       走完时对寄存器做什么，次序和 {@code Registers.Op} 一样：不做、加一、清零、记下读数
     * @param register 第几个寄存器，从 1 数
     */
    public record Row(int pegs, int test, int next, int op, int register) {}

    /**
     * @param rows   空着没有卡是 null
     * @param at     正走着第几步
     * @param more   还添得下一步
     * @param input  左面信号有没有
     * @param memory 插着存储板
     * @param cell   板上的电池剩几成；没有是 −1
     */
    public record View(List<Row> rows, int at, int outputs, boolean more, boolean input, boolean powered, boolean on, boolean memory, double cell) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        window(c, CARD_X, CARD_Y, CARD_W, CARD_H, 0x1a1d20);
        if (v.rows == null) c.dotBox(CARD_X + 9, CARD_Y + 7, CARD_W - 19, CARD_H - 15, Pal.HINT); else card(c);
        memory(c, CARD_X, BOARD_SLOT_Y, CARD_W, BOARD_SLOT_H, v.memory, v.cell, v.powered);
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
            if (step.test == 5 && row + 1 < v.rows.size()) c.poly(0x6c6250, NEXT_X - 2, y + 9, NEXT_X + 4, y + 9, NEXT_X + 1, y + 11); // not enough: the next line
            if (step.test != 4) c.rect(VALUE_X, y + 1, VALUE_W, ROW - 2, 0x17181b);
            c.poly(0xd9c48e, NEXT_X - 2, y + 2, NEXT_X + 3, y + 5, NEXT_X - 2, y + 9);
            digits(c, String.valueOf(step.next + 1), NEXT_X + 7, y + 3, 0xd9c48e);
            if (v.memory) op(c, OP_X, y + 1, step);
        }
        if (v.rows != null) flow(c, v, t);
    }

    /** 存储板的插槽：板上四片存储器，旁边夹着一节干电池。 */
    public static void memory(SceneCanvas c, int x, int y, int w, int h, boolean fitted, double cell, boolean powered) {
        window(c, x, y, w, h, 0x1a1d20);
        if (!fitted) {
            c.dotBox(x + 4, y + 4, w - 9, h - 9, Pal.HINT);
            return;
        }
        face(c, x + 3, y + 3, w - 6, h - 6, new int[] {0x14301e, 0x204c30, 0x2e6840, 0x3f8354, 0x7ab38a}, 1);
        for (int k = 0; k < 4; k++) {
            c.rect(x + 6 + k % 2 * 14, y + 6 + k / 2 * 7, 12, 5, 0x17181b);
            if (powered || cell > 0) c.rect(x + 7 + k % 2 * 14, y + 7 + k / 2 * 7, 1, 1, 0x6fe08e);
        }
        if (cell < 0) {
            c.dotBox(x + w - 21, y + 7, 15, 9, Pal.HINT);
            return;
        }
        c.rect(x + w - 21, y + 7, 14, 9, 0x8c8f94);
        c.rect(x + w - 7, y + 10, 2, 3, Pal.BRASS[3]);
        c.rect(x + w - 20, y + 8, Math.round(12 * cell), 7, cell < .15 ? 0xd24a36 : 0xc9a24a);
    }

    /** 对寄存器做的事和它的号数。 */
    private static void op(SceneCanvas c, int x, int y, Row step) {
        boolean used = step.op > 0 || step.test == 5;
        c.rect(x, y, OP_W, ROW - 2, used ? 0x17181b : 0x25221e);
        int p = 0x8fd3e8;
        switch (step.op) {
            case 1 -> {
                c.rect(x + 2, y + 4, 7, 1, p);
                c.rect(x + 5, y + 1, 1, 7, p);
            }
            case 2 -> digits(c, "0", x + 4, y + 2, p);
            case 3 -> {
                c.rect(x + 2, y + 7, 7, 1, p);
                c.poly(p, x + 2, y + 3, x + 9, y + 3, x + 5, y + 7);
                c.rect(x + 5, y + 1, 1, 3, p);
            }
            default -> { }
        }
        if (used) digits(c, String.valueOf(step.register), x + 16, y + 2, 0xbfe6f2);
    }

    private static void card(SceneCanvas c) {
        int x = CARD_X + 9, y = CARD_Y + 6;
        face(c, x, y, CARD_W - 18, CARD_H - 12, new int[] {0x14301e, 0x204c30, 0x2e6840, 0x3f8354, 0x7ab38a}, 1);
        for (int k = 0; k < 4; k++) c.rect(x + 5 + k * 8, y + 3, 6, 5, 0x17181b);
        for (int k = 0; k < 9; k++) c.rect(x + 3 + k * 4, y + CARD_H - 19, 3, 5, 0xe3c05e);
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
            case 5 -> { // a counter's drum, and the sign for enough
                c.rect(x, y + 1, 10, 7, 0x8fd3e8);
                c.rect(x + 1, y + 2, 8, 5, 0x17181b);
                c.line(x + 2, y + 4, x + 4, y + 6, 0xbfe6f2);
                c.line(x + 4, y + 6, x + 7, y + 2, 0xbfe6f2);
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
            double from = BOARD_Y + 6 + row * ROW, to = BOARD_Y + 6 + next * ROW, out = FLOW_X + 8 + (next == row + 1 ? 0 : 4 + Math.min(26, Math.abs(next - row) * 3));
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
