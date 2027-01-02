package com.trtr.scene;

import static com.trtr.scene.PanelArt.*;
import static com.trtr.scene.SceneArt.*;

/** 减载开关的面板：扇形表上黑针是此刻的频率（直流是电压），红针是低过就断，绿针是回来就合；右边是灯、等多久的旋钮、三档扳手和合闸按钮。 */
public final class LoadSwitchScene {
    public static final int PIVOT_X = MeterScene.PIVOT_X, PIVOT_Y = MeterScene.PIVOT_Y;
    public static final int SIDE = 212, SIDE_W = 112, LAMP_X = 226, LAMP_Y = 20, GRADE_Y = 12, READ_Y = 34, KNOB_X = 236, KNOB_Y = 74, KNOB_R = 13;
    public static final int PUSH_X = 296, PUSH_Y = 72, LEVER_X = 214, LEVER_W = 108, LEVER_Y = 112;

    /**
     * @param needle 此刻在刻度的几成；没有电是 NaN
     * @param drop   低过它就断
     * @param pick   高过它、站得住，才合
     * @param delay  等多久的旋钮转到几成
     * @param lever  0 断开，1 自动，2 断了要人来合
     * @param waited 等到几成了；没在等是 0
     */
    public record View(double needle, double drop, double pick, double from, double to, double delay, int lever, boolean closed, double waited, boolean live) {}

    public static void paint(SceneCanvas c, View v, double t) {
        cabinet(c);
        MeterScene.sector(c, v.from, v.to);
        MeterScene.band(c, 0, v.drop, 0xd24a36);
        MeterScene.band(c, v.pick, 1, 0x4fa45c);
        MeterScene.pointer(c, v.drop, true, 0xd24a36);
        MeterScene.pointer(c, v.pick, false, 0x4fa45c);
        MeterScene.needle(c, v.needle);
        lamp(c, LAMP_X, LAMP_Y, 5, 0x6fe08e, v.closed && v.live);
        plate(c, LAMP_X + 12, GRADE_Y, SIDE + SIDE_W - LAMP_X - 12, 17);
        window(c, SIDE, READ_Y, SIDE_W, 15, DARK);
        knob(c, KNOB_X, KNOB_Y, KNOB_R, v.delay);
        if (v.waited > 0) for (int k = 0; k <= 40 * Math.min(1, v.waited); k++) { // how much of the wait is over
            double a = angle(k / 40.0);
            c.rect(KNOB_X + Math.sin(a) * (KNOB_R + 7), KNOB_Y - Math.cos(a) * (KNOB_R + 7), 2, 2, 0xffc24a);
        }
        // the knife of it: two jaws and the blade, seen from the side
        c.oval(PUSH_X, PUSH_Y + 2, 13, 11, BLACK[0]);
        c.oval(PUSH_X, PUSH_Y - 1, 12, 10, v.closed ? 0x2f5a3a : 0x4fa45c);
        c.oval(PUSH_X - 3, PUSH_Y - 4, 4, 2, v.closed ? 0x4b7a56 : 0xa9e0b2);
        slide(c, LEVER_X, LEVER_Y + 14, LEVER_W, 3, v.lever);
        for (int k = 0; k < 3; k++) {
            double s = stop(LEVER_X, LEVER_W, 3, k);
            int colour = k == v.lever ? 0xf3efe2 : Pal.mix(ENAMEL[2], ENAMEL[0], .45);
            c.rect(s - 9, LEVER_Y + 7, 6, 2, colour);
            c.rect(s + 4, LEVER_Y + 7, 6, 2, colour);
            if (k == 0) c.line(s - 4, LEVER_Y + 7, s + 3, LEVER_Y, colour, 2);
            else c.line(s - 4, LEVER_Y + 7, s + 4, LEVER_Y + 7, colour, 2);
            if (k == 1) for (int i = 0; i < 9; i++) c.rect(s - 4 + i, LEVER_Y + 2 - Math.round(2 * Math.sin(i * Math.PI / 4)), 1, 1, colour); // by itself
            if (k == 2) { // a hand's push button over it
                c.rect(s - 3, LEVER_Y - 1, 7, 2, colour);
                c.rect(s, LEVER_Y + 1, 1, 4, colour);
            }
        }
    }

    private LoadSwitchScene() {}
}
