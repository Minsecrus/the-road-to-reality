package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;

/** 长图记录仪的柜面：一大张走着的纸、旁边的刻度，右边一列是制式、走纸两根横杆和计数器，底下两块铭牌。 */
public final class RecorderScene {
    public static final int CHART_X = 16, CHART_Y = 10, CHART_W = 210, CHART_H = 94, RULE_X = 228, RULE_W = 30;
    public static final int SIDE = 266, SIDE_W = 60, FEED_Y = 12, PACE_Y = 44, COUNT_Y = 76, ZERO_Y = 95, PLATE_Y = 122, POWER_X = 18;

    /**
     * @param feed   制式：读数、时长、计数
     * @param pace   走纸在第几档
     * @param closed 触点此刻合着（听触点的时候）
     */
    public record View(double reading, byte[] trend, int feed, int pace, int paces, double secondsPerDot, boolean closed, boolean powered, boolean on, double low, double high) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        window(c, CHART_X, CHART_Y, CHART_W, CHART_H, CARD);
        int x = CHART_X + 3, y = CHART_Y + 3, w = CHART_W - 6, h = CHART_H - 6;
        paper(c, x, y, w, h, v.powered ? t * w / Math.max(1, v.trend.length) / v.secondsPerDot : 0, 30);
        curve(c, x, y, w, h, v.trend, PEN);
        byte last = v.trend.length == 0 ? -1 : v.trend[v.trend.length - 1];
        double at = y + h - 3 - (h - 6) * Math.max(0, last) / 100.0;
        boolean down = v.powered && last >= 0;
        c.line(x + w - 1, at, x + w + 2, down ? at : at - 4, BLACK[3]);
        c.rect(x + w - 2, down ? at - 1 : at - 5, 3, 3, PEN);
        ControllerScene.knife(c, CHART_X, CHART_Y + CHART_H, CHART_W);
        rule(c, RULE_X, CHART_Y, RULE_W, CHART_H, v.low, v.high);
        if (!Double.isNaN(v.reading)) {
            double here = ruleY(CHART_Y, CHART_H, v.reading);
            c.poly(0x1d1b1e, RULE_X + 2, here - 3, RULE_X + 11, here, RULE_X + 2, here + 4);
        }
        // what it listens to: a level, the length of a closing, the number of closings
        slide(c, SIDE, FEED_Y + 14, SIDE_W, 3, v.feed);
        for (int k = 0; k < 3; k++) {
            double s = stop(SIDE, SIDE_W, 3, k);
            int colour = k == v.feed ? 0xf3efe2 : Pal.mix(ENAMEL[2], ENAMEL[0], .45);
            if (k == 0) for (int i = -6; i <= 6; i++) c.rect(s + i, FEED_Y + 5 - Math.round(3 * Math.sin(i / 2.0)), 1, 2, colour);
            else if (k == 1) {
                c.line(s - 7, FEED_Y + 9, s - 4, FEED_Y + 9, colour);
                c.rect(s - 4, FEED_Y + 2, 1, 8, colour);
                c.rect(s - 4, FEED_Y + 2, 8, 1, colour);
                c.rect(s + 4, FEED_Y + 2, 1, 8, colour);
                c.line(s + 4, FEED_Y + 9, s + 7, FEED_Y + 9, colour);
            } else for (int i = -6; i <= 6; i += 3) c.rect(s + i, FEED_Y + 2, 1, 8, colour);
        }
        if (v.feed > 0) lamp(c, SIDE + SIDE_W / 2.0, FEED_Y + 29, 1, 0xffc24a, v.closed && v.powered);
        slide(c, SIDE, PACE_Y + 14, SIDE_W, v.paces, v.pace);
        for (int k = 0; k < v.paces; k++) {
            double s = stop(SIDE, SIDE_W, v.paces, k);
            int colour = k == v.pace ? 0xf3efe2 : Pal.mix(ENAMEL[2], ENAMEL[0], .45);
            for (int i = 0; i < v.paces - k; i++) for (int j = 0; j < 4; j++) { // more chevrons, faster paper
                c.rect(s - 2 * (v.paces - k) + i * 4 + j, PACE_Y + 2 + j, 1, 1, colour);
                c.rect(s - 2 * (v.paces - k) + i * 4 + j, PACE_Y + 8 - j, 1, 1, colour);
            }
        }
        window(c, SIDE, COUNT_Y, SIDE_W, 15, 0x17181b);
        c.oval(SIDE + SIDE_W / 2.0, ZERO_Y + 8, 7, 7, BLACK[0]);
        c.oval(SIDE + SIDE_W / 2.0, ZERO_Y + 7, 6, 6, BLACK[2]);
        digits(c, "0", SIDE + SIDE_W / 2.0 - 1, ZERO_Y + 5, 0xf3efe2);
        plate(c, 48, PLATE_Y, 102, 17);
        plate(c, 154, PLATE_Y, 104, 17);
        toggle(c, POWER_X, PLATE_Y - 1, v.on);
        lamp(c, POWER_X + 21, PLATE_Y + 4, 2, 0xffc24a, v.powered);
        if (!v.powered) c.faded(.28, () -> c.rect(CHART_X + 3, CHART_Y + 3, CHART_W - 6, CHART_H - 6, 0x202428));
    }

    private RecorderScene() {}
}
