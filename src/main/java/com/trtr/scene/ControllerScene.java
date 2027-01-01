package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

/** 过程调节器的柜面：左边走着的记录纸，旁边一条刻度，黑针是测得的值，红指针是设定值，拖着走；右边开度、三只旋钮、两块铭牌。 */
public final class ControllerScene {
    public static final int CHART_X = 16, CHART_Y = 10, CHART_W = 150, CHART_H = 94, RULE_X = 168, RULE_W = 30;
    public static final int TEAR_Y = 104, SIDE = 208, SIDE_W = 116, OUTPUT_Y = 10, READ_Y = 37, KNOB_Y = 71, KNOB_R = 12;
    public static final int[] KNOB_X = {226, 266, 306};
    public static final int QUANTITY_Y = 103, RANGE_Y = 124, LOW_Y = 120;
    public static final int POWER_X = 18, RELAY_X = 46, SENSE_X = 112;

    /**
     * @param reading  测得的值在刻度上的几成；读不到是 NaN
     * @param output   开度 0～1
     * @param knobs    比例带、积分时间、周期三只旋钮各转到几成
     * @param reverse  反作用：测高了开大
     * @param wired    开度走仪表线，继电器歇着
     */
    public record View(double reading, double setpoint, double output, byte[] trend, byte[] opening, double[] knobs, boolean reverse, boolean closed, double wear,
            boolean wired, boolean powered, boolean on, double low, double high) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        window(c, CHART_X, CHART_Y, CHART_W, CHART_H, CARD);
        int x = CHART_X + 3, y = CHART_Y + 3, w = CHART_W - 6, h = CHART_H - 6;
        paper(c, x, y, w, h, v.powered ? t * w / Math.max(1, v.trend.length) : 0, 24);
        double mark = y + h - 3 - (h - 6) * Math.clamp(v.setpoint, 0, 1);
        for (int k = 0; k < w; k += 5) c.rect(x + k, mark, 3, 1, 0xd24a36);
        curve(c, x, y, w, h, v.opening, OPENING);
        curve(c, x, y, w, h, v.trend, PEN);
        pens(c, v, x + w, y, h);
        knife(c, CHART_X, TEAR_Y, CHART_W);

        rule(c, RULE_X, CHART_Y, RULE_W, CHART_H, v.low, v.high);
        if (!Double.isNaN(v.reading)) {
            double at = ruleY(CHART_Y, CHART_H, v.reading);
            c.poly(0x1d1b1e, RULE_X + 2, at - 3, RULE_X + 11, at, RULE_X + 2, at + 4);
        }
        double set = ruleY(CHART_Y, CHART_H, v.setpoint);
        c.poly(0x6e1f16, RULE_X + RULE_W - 9, set, RULE_X + RULE_W + 1, set - 5, RULE_X + RULE_W + 8, set - 5, RULE_X + RULE_W + 8, set + 6, RULE_X + RULE_W + 1, set + 6);
        c.poly(0xd24a36, RULE_X + RULE_W - 7, set, RULE_X + RULE_W + 1, set - 4, RULE_X + RULE_W + 7, set - 4, RULE_X + RULE_W + 7, set + 4, RULE_X + RULE_W + 1, set + 4);
        c.rect(RULE_X + RULE_W + 2, set - 2, 4, 1, 0xf3a08f);

        // the opening: how far the valve, or how much of the time the contact
        window(c, SIDE, OUTPUT_Y, SIDE_W, 24, CARD);
        for (int k = 0; k <= 20; k++) c.rect(SIDE + 8 + (SIDE_W - 16) * k / 20.0, OUTPUT_Y + 13, 1, k % 5 == 0 ? 6 : 3, INK);
        digits(c, "0", SIDE + 5, OUTPUT_Y + 5, INK);
        digits(c, "50", SIDE + SIDE_W / 2.0 - 3, OUTPUT_Y + 5, INK);
        digits(c, "100", SIDE + SIDE_W - 15, OUTPUT_Y + 5, INK);
        double at = SIDE + 8 + (SIDE_W - 16) * Math.clamp(v.output, 0, 1);
        c.rect(SIDE + 8, OUTPUT_Y + 20, at - SIDE - 8, 2, OPENING);
        c.poly(0x7a5414, at - 3, OUTPUT_Y + 2, at + 4, OUTPUT_Y + 2, at, OUTPUT_Y + 12);
        c.line(at, OUTPUT_Y + 10, at, OUTPUT_Y + 20, 0x7a5414);

        window(c, SIDE, READ_Y, SIDE_W, 15, DARK);
        for (int k = 0; k < 3; k++) knob(c, KNOB_X[k], KNOB_Y, KNOB_R, v.knobs[k]);
        plate(c, SIDE, QUANTITY_Y, SIDE_W, 17);
        plate(c, SIDE, RANGE_Y, SIDE_W, 17);

        toggle(c, POWER_X, LOW_Y + 3, v.on);
        lamp(c, POWER_X + 20, LOW_Y + 8, 2, 0xffc24a, v.powered);
        relay(c, v, t);
        sense(c, v.reverse);
        if (!v.powered) c.faded(.28, () -> c.rect(CHART_X + 3, CHART_Y + 3, CHART_W - 6, CHART_H - 6, 0x202428));
    }

    /** 两支笔停在纸的最新一格上。 */
    private static void pens(SceneCanvas c, View v, double x, double y, double h) {
        byte last = v.trend.length == 0 ? -1 : v.trend[v.trend.length - 1];
        double at = y + h - 3 - (h - 6) * Math.max(0, last) / 100.0;
        boolean down = v.powered && last >= 0;
        c.line(x - 1, at, x + 2, down ? at : at - 4, BLACK[3], 1);
        c.rect(x - 2, down ? at - 1 : at - 5, 3, 3, PEN);
    }

    /** 撕纸的刀口，下面露着一截纸头。 */
    static void knife(SceneCanvas c, double x, double y, double w) {
        c.poly(0xd8d0b8, x + 8, y + 3, x + w - 8, y + 3, x + w - 10, y + 10, x + w - 40, y + 9, x + w - 62, y + 11, x + 50, y + 9, x + 24, y + 11, x + 10, y + 9);
        c.poly(CARD, x + 9, y + 3, x + w - 10, y + 3, x + w - 12, y + 8, x + w - 42, y + 7, x + w - 64, y + 9, x + 48, y + 7, x + 22, y + 9, x + 11, y + 7);
        face(c, x, y, w, 5, Pal.STEEL, 1);
        for (double at = x + 3; at < x + w - 3; at += 3) c.rect(at, y + 4, 1, 2, Pal.STEEL[1]);
    }

    private static void relay(SceneCanvas c, View v, double t) {
        int x = RELAY_X, y = LOW_Y;
        window(c, x, y, 58, 24, 0x23282b);
        c.faded(v.wired ? .35 : 1, () -> contact(c, x + 8, y + 3, v.closed && !v.wired, v.wear));
        if (v.wired) { // the pair of cores leaving by the top, and the current in it
            c.line(x + 50, y + 2, x + 50, y + 18, 0xb8433a, 2);
            c.line(x + 54, y + 2, x + 54, y + 18, 0x2f3a46, 2);
            if (v.powered) for (int k = 0; k < 3; k++) c.rect(x + 50, y + 18 - (t * 10 + k * 6) % 17, 2, 2, 0xffd98a);
        }
    }

    /** 作用方向：左边小三角是测得的值，右边大三角是开度。 */
    private static void sense(SceneCanvas c, boolean reverse) {
        int x = SENSE_X, y = LOW_Y;
        slide(c, x + 2, y + 14, 50, 2, reverse ? 1 : 0);
        for (int k = 0; k < 2; k++) {
            double at = stop(x + 2, 50, 2, k);
            int colour = reverse == (k == 1) ? 0xf3efe2 : Pal.mix(ENAMEL[2], ENAMEL[0], .45);
            if (k == 0) c.poly(colour, at - 8, y + 3, at - 2, y + 3, at - 5, y + 8); else c.poly(colour, at - 5, y + 3, at - 2, y + 8, at - 8, y + 8);
            c.poly(colour, at + 4, y + 1, at + 8, y + 9, at, y + 9);
        }
    }

    private ControllerScene() {}
}
