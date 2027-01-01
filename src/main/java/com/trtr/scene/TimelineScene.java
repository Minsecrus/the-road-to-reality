package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;

import java.util.List;

/**
 * 事件记录仪摊开的那张纸：屏上每件仪表一道，共一条时间轴，越往右越近。首发那一刻一条红线从上贯到下，动过的按先后排在最上面，
 * 右边写着名次和晚了几秒。一道是曲线还是一通一断，看那件仪表。
 */
public final class TimelineScene {
    public static final int ROWS = 10, ROW = 11, TOP = 20, NAME_X = 16, NAME_W = 84, LANE_X = 102, LANE_W = 180, ORDER_X = 284, ORDER_W = 42;
    public static final int FOOT_Y = 132, RESET_X = 306, RESET_Y = 139, NOTE_X = 16, NOTE_W = 276;

    /**
     * 一道。
     *
     * @param curve 从早到晚，百分数，−1 是空白
     * @param on    报着警的那几段，成对的起止，按 curve 的下标算，可以是小数
     * @param order 第几个动的，0 是没动
     */
    public record Lane(byte[] curve, double[] on, boolean contact, int order) {}

    /**
     * @param first 首发在 curve 的哪一点；没有是 −1
     * @param skip  上面卷过去了几道
     * @param held  录满停住了
     * @param hover 鼠标在时间轴的哪一点；不在是 −1
     */
    public record View(List<Lane> lanes, double first, int skip, boolean triggered, boolean held, boolean powered, double hover) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        window(c, NAME_X - 2, 8, ORDER_X + ORDER_W - NAME_X + 4, TOP + ROWS * ROW - 6, CARD);
        int length = v.lanes.isEmpty() ? 300 : v.lanes.getFirst().curve.length;
        for (int k = length; k > 0; k -= 10) {
            double x = x(k - 1, length);
            boolean minute = (length - k) % 60 == 0;
            c.rect(x, 11, 1, minute ? 8 : 2, INK);
            if (minute) c.rect(x, TOP, 1, ROWS * ROW, RULE);
            if (minute && k < length) digits(c, "-" + (length - k) / 60, x + 2, 14, 0x8f8878);
        }
        for (int row = 0; row <= ROWS; row++) c.rect(NAME_X, TOP + row * ROW, ORDER_X + ORDER_W - NAME_X, 1, row == 0 ? 0x8f8878 : 0xe0d9c2);
        for (int row = 0; row < ROWS && row + v.skip < v.lanes.size(); row++) lane(c, v.lanes.get(row + v.skip), TOP + row * ROW, length);
        if (v.first >= 0) {
            double x = x(v.first, length);
            c.rect(x, 9, 1, TOP + ROWS * ROW - 9, 0xd24a36);
            c.poly(0xd24a36, x - 3, 9, x + 4, 9, x, 15);
        }
        if (v.hover >= 0) for (int y = TOP; y < TOP + ROWS * ROW; y += 3) c.rect(x(v.hover, length), y, 1, 1, 0x5c6a86);
        if (v.lanes.size() > ROWS) { // how far down the sheet
            double span = ROWS * ROW, tall = span * ROWS / v.lanes.size();
            c.rect(ORDER_X + ORDER_W - 1, TOP, 2, span, 0xd9d1b8);
            c.rect(ORDER_X + ORDER_W - 1, TOP + span * v.skip / v.lanes.size(), 2, tall, BLACK[3]);
        }
        window(c, NOTE_X - 2, FOOT_Y, NOTE_W, 14, DARK);
        c.oval(RESET_X, RESET_Y + 1, 9, 7, BLACK[0]);
        boolean lit = v.triggered && v.powered && (v.held || Math.floor(t * 3) % 2 == 0);
        c.oval(RESET_X, RESET_Y - 1, 8, 6, lit ? 0xffc24a : 0x6b5a2e);
        c.oval(RESET_X - 2, RESET_Y - 3, 3, 1, lit ? 0xfff2c3 : 0x96855a);
        if (lit) c.glow(RESET_X, RESET_Y, 18, 0xffc24a, .4);
        if (!v.powered) c.faded(.28, () -> c.rect(NAME_X, 10, ORDER_X + ORDER_W - NAME_X, TOP + ROWS * ROW - 10, 0x202428));
    }

    private static void lane(SceneCanvas c, Lane lane, int y, int length) {
        if (lane.order > 0) c.rect(NAME_X, y + 1, 2, ROW - 1, lane.order == 1 ? 0xd24a36 : 0xd9a84e);
        if (lane.contact) {
            for (int k = 0; k < length; k++) if (lane.curve[k] > 50) c.rect(x(k, length), y + 3, 1, ROW - 4, 0x7f93c4); // on, and nobody's alarm
            for (int k = 0; k + 1 < lane.on.length; k += 2) {
                double from = Math.max(0, lane.on[k]), to = Math.max(from, lane.on[k + 1]);
                c.rect(x(from, length), y + 3, Math.max(1, x(to, length) - x(from, length)), ROW - 4, lane.order == 1 ? 0xd24a36 : 0xc08a2a);
            }
            int gap = -1;
            for (int k = 0; k <= length; k++) { // the line while it is off; nothing where nobody was there to write
                boolean known = k < length && lane.curve[k] >= 0;
                if (known && gap < 0) gap = k;
                if (!known && gap >= 0) {
                    c.rect(x(gap, length), y + ROW - 2, Math.max(1, x(k - 1, length) - x(gap, length)), 1, PEN);
                    gap = -1;
                }
            }
            return;
        }
        for (int k = 1; k < length; k++) {
            if (lane.curve[k] < 0 || lane.curve[k - 1] < 0) continue;
            boolean over = false;
            for (int j = 0; j + 1 < lane.on.length; j += 2) over |= k >= lane.on[j] && k <= lane.on[j + 1];
            c.line(x(k - 1, length), y + ROW - 2 - (ROW - 4) * lane.curve[k - 1] / 100.0, x(k, length), y + ROW - 2 - (ROW - 4) * lane.curve[k] / 100.0, over ? 0xd24a36 : PEN);
        }
    }

    /** 第 point 点画在哪一列。 */
    public static double x(double point, int length) {
        return LANE_X + Math.round(point * (LANE_W - 1) / (length - 1));
    }

    /** 鼠标在哪一点。 */
    public static double point(double mouseX, int length) {
        return Math.clamp((mouseX - LANE_X) / (LANE_W - 1), 0, 1) * (length - 1);
    }

    private TimelineScene() {}
}
