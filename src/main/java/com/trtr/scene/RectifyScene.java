package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

/**
 * 精馏柱。左边是玻璃釜和柱子：蒸气往上爬，冷凝了的一股收进瓶子，几股压回柱里。右边和柱子一样高的一幅是各层有多脏：
 * 从釜底一条条斜上去，越往左越干净。底下四格是四档回流，蓝条是干净多少，橙条是多花多少工夫，点哪格用哪格。
 * 只用 JDK，输入是一份 {@link View}。
 */
public final class RectifyScene {
    /** 一种杂质：颜色，和爬过 0、1、2……节以后还有多少（每立方厘米几个，取常用对数）。 */
    public record Line(int rgb, double[] log) {}

    /** 一档回流：收一份压回几份；clean 是最脏的那种降了几成路（0～1），slow 是时间占最慢那档的几成。 */
    public record Step(int parts, double clean, double slow) {}

    /**
     * @param sections 叠了几节，most 是至多几节
     * @param level    釜里装到几成；boiling 是正蒸着
     * @param potK     釜几度，topK 是柱顶几度
     * @param bottles  几只空瓶，receiving 是正接着的那瓶满了几成，full 是接满了几瓶
     */
    public record View(int sections, int most, double level, boolean boiling, double potK, double topK, int bottles, double receiving, int full, List<Line> lines, double goal, List<Step> steps, int chosen) {}

    public static final int COLUMN_X = 46, COLUMN_W = 20, TOP = 16, SECTION_H = 9, POT_X = 30, POT_Y = 72, POT_W = 52, POT_H = 30, RECEIVER_X = 94, RECEIVER_Y = 62, RECEIVER_W = 42, RECEIVER_H = 40;
    public static final int SCALE_X = 14, SCALE_Y = 10, SCALE_H = 88, GRAPH_X = 146, GRAPH_Y = 4, GRAPH_W = 186, GRAPH_H = 98, STEPS_X = 12, STEPS_Y = 106, STEPS_W = 320, STEPS_H = 42;
    /** 图上横着从 10⁸ 到 10¹⁸。 */
    private static final double LOW = 8, HIGH = 18.4;
    private static final int LANE_X = GRAPH_X + 8, LANE_W = GRAPH_W - 16;
    private static final int GLASS = 0xbfe3e6, LIQUID = 0x8fb9c9;

    public static double stepX(int index, int steps) {
        return STEPS_X + 5 + (double) (STEPS_W - 10) * index / steps;
    }

    public static int stepAt(double x, int steps) {
        return (int) Math.clamp(Math.floor((x - STEPS_X - 5) / (STEPS_W - 10) * steps), 0, steps - 1);
    }

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        column(c, t, v);
        receiver(c, t, v);
        scale(c, v);
        graph(c, v);
        steps(c, t, v);
    }

    private static int floorOf(int section) {
        return POT_Y - section * SECTION_H;
    }

    private static void column(SceneCanvas c, double t, View v) {
        double mid = COLUMN_X + COLUMN_W / 2.0;
        int parts = v.steps.isEmpty() ? 0 : v.steps.get(v.chosen).parts();
        // heating mantle, flask
        face(c, POT_X - 2, POT_Y + 16, POT_W + 4, 16, IRON, 3);
        c.oval(mid, POT_Y + 14, 25, 14, 0x172029);
        c.oval(mid, POT_Y + 14, 24, 13, mix(GLASS, 0x1c262c, .72));
        if (v.level > 0) {
            double high = 3 + 21 * Math.min(1, v.level);
            c.push();
            c.clip(POT_X - 2, (int) (POT_Y + 27 - high), POT_W + 4, (int) Math.ceil(high));
            c.oval(mid, POT_Y + 14, 23, 12, LIQUID);
            c.pop();
            for (int i = 0; v.boiling && i < 9; i++) {
                double rise = (t * 1.3 + i * .31) % 1;
                c.oval(mid - 14 + i * 11 % 29, POT_Y + 24 - rise * high * .7, 1 + rise * 1.5, 1 + rise * 1.5, 0xe6f8fa);
            }
        }
        c.line(mid - 18, POT_Y + 8, mid - 12, POT_Y + 4, 0xf0ffff);
        if (v.boiling) c.glow(mid, POT_Y + 30, 26, 0xff8a3c, .4);
        for (int i = 0; i < v.most; i++) {
            int y = floorOf(i + 1);
            if (i >= v.sections) {
                c.dotBox(COLUMN_X, y, COLUMN_W - 1, SECTION_H - 1, HINT);
                continue;
            }
            c.rect(COLUMN_X, y, COLUMN_W, SECTION_H, 0x172029);
            c.rect(COLUMN_X + 1, y, COLUMN_W - 2, SECTION_H - 1, mix(GLASS, 0x1c262c, .7));
            c.seed(40 + i);
            for (int k = 0; k < 9; k++) c.rect(COLUMN_X + c.random(3, COLUMN_W - 6), y + c.random(1, SECTION_H - 4), 3, 2, k % 2 == 0 ? 0xd8eef0 : 0x8fb0b6); // glass rings
            c.rect(COLUMN_X, y + SECTION_H - 1, COLUMN_W, 1, 0xe6f2f2);
            if (!v.boiling) continue;
            for (int k = 0; k < Math.min(5, 1 + parts / 4); k++) c.rect(COLUMN_X + 4 + k * 3, y + (t * 14 + k * 5 + i * 3) % (SECTION_H - 2), 1, 3, 0x6fb7d8); // what is sent back trickles down
            for (int k = 0; k < 2; k++) {
                double rise = (t * 1.1 + k * .5 + i * .2) % 1, u = COLUMN_X + 6 + (int) (rise * 20 + i * 5) % 9;
                c.faded(.6, () -> c.oval(u, y + SECTION_H * (1 - rise), 1.5, 1.5, 0xffffff));
            }
        }
        if (v.sections <= 0) return;
        // the condenser head: what is sent back against what is taken
        int top = floorOf(v.sections);
        c.rect(COLUMN_X + 6, top - 6, 8, 6, 0x9fc4c8);
        face(c, COLUMN_X - 2, top - 14, 24, 9, COPPER, 2);
        c.line(COLUMN_X + 22, top - 9, RECEIVER_X + 14, top - 2, 0x172029, 4);
        c.line(COLUMN_X + 22, top - 9, RECEIVER_X + 14, top - 2, 0xbfe3e6, 2);
        c.rect(RECEIVER_X + 12, top - 3, 4, RECEIVER_Y - top + 6, 0x172029);
        c.rect(RECEIVER_X + 13, top - 3, 2, RECEIVER_Y - top + 6, 0xbfe3e6);
        if (v.boiling && v.receiving > 0) for (int i = 0; i < 3; i++) c.rect(RECEIVER_X + 13, top + (t * 26 + i * 17) % Math.max(4, RECEIVER_Y - top + 2), 2, 3, 0x5fa8cc);
    }

    private static void receiver(SceneCanvas c, double t, View v) {
        face(c, RECEIVER_X, RECEIVER_Y + 34, RECEIVER_W, 6, TIMBER, 1);
        if (v.receiving > 0 || v.bottles > 0) bottle(c, RECEIVER_X + 7, RECEIVER_Y + 8, v.receiving, v.receiving <= 0);
        else c.dotBox(RECEIVER_X + 7, RECEIVER_Y + 8, 14, 25, HINT);
        for (int i = 0; i < Math.min(2, v.full); i++) bottle(c, RECEIVER_X + 24 + i * 3, RECEIVER_Y + 8 - i * 3, 1, false);
    }

    private static void bottle(SceneCanvas c, int x, int y, double fill, boolean faint) {
        Runnable draw = () -> {
            c.rect(x + 4, y, 6, 6, 0x172029);
            c.rect(x + 5, y, 4, 6, 0xa8ccd0);
            c.rect(x, y + 5, 14, 21, 0x172029);
            c.rect(x + 1, y + 6, 12, 19, mix(GLASS, 0x1c262c, .6));
            double high = 18 * Math.clamp(fill, 0, 1);
            c.rect(x + 1, y + 25 - high, 12, high, LIQUID);
            if (high > 1) c.rect(x + 1, y + 25 - high, 12, 1, 0xe6f8fa);
            c.rect(x + 2, y + 8, 1, 14, 0xeefcff);
        };
        if (faint) c.faded(.55, draw); else draw.run();
    }

    private static double scaleY(double kelvin) {
        return SCALE_Y + SCALE_H - Math.clamp((kelvin - 285) / 75, 0, 1) * SCALE_H;
    }

    private static void scale(SceneCanvas c, View v) {
        c.rect(SCALE_X + 3, SCALE_Y - 2, 6, SCALE_H + 6, 0x172029);
        c.rect(SCALE_X + 4, SCALE_Y - 1, 4, SCALE_H + 4, 0xdfeaea);
        for (int i = 0; i <= 7; i++) c.rect(SCALE_X + 4, scaleY(290 + i * 10), 2, 1, 0x51606a);
        mark(c, scaleY(v.potK), 0xff9a3c);
        if (v.boiling && v.sections > 0) {
            mark(c, scaleY(v.topK), 0x6fb7ff);
            c.rect(SCALE_X + 5, scaleY(v.topK), 2, Math.max(0, scaleY(v.potK) - scaleY(v.topK)), 0xd2452e);
        }
    }

    private static void mark(SceneCanvas c, double y, int rgb) {
        c.poly(0x172029, SCALE_X + 8, y, SCALE_X + 15, y - 4, SCALE_X + 15, y + 5);
        c.poly(rgb, SCALE_X + 9, y, SCALE_X + 14, y - 3, SCALE_X + 14, y + 4);
    }

    private static double logX(double log) {
        return LANE_X + Math.clamp((log - LOW) / (HIGH - LOW), 0, 1) * LANE_W;
    }

    private static void graph(SceneCanvas c, View v) {
        face(c, GRAPH_X, GRAPH_Y, GRAPH_W, GRAPH_H, BRASS, 3);
        c.rect(GRAPH_X + 4, GRAPH_Y + 4, GRAPH_W - 8, GRAPH_H - 8, 0x1b2126);
        for (int k = (int) LOW; k <= HIGH; k++) c.rect(logX(k), GRAPH_Y + 5, 1, GRAPH_H - 10, 0x2a343a);
        for (int i = 0; i <= v.most; i++) c.rect(LANE_X, floorOf(i), LANE_W, 1, i <= v.sections ? 0x3a474e : 0x262e33);
        c.rect(GRAPH_X + 5, GRAPH_Y + 5, logX(v.goal) - GRAPH_X - 5, GRAPH_H - 10, 0x1d3329);
        for (int k = (int) LOW; k < v.goal; k++) c.rect(logX(k), GRAPH_Y + 5, 1, GRAPH_H - 10, 0x2a4637);
        c.rect(logX(v.goal), GRAPH_Y + 5, 1, GRAPH_H - 10, 0xf2f6e8);
        for (Line line : v.lines) {
            double x = logX(line.log[0]), y = floorOf(0) + 20;
            c.line(x, y, x, floorOf(0), line.rgb, 2);
            for (int i = 1; i < line.log.length; i++) {
                double toX = logX(line.log[i]), fromX = logX(line.log[i - 1]);
                if (i <= v.sections) c.line(fromX, floorOf(i - 1), toX, floorOf(i), line.rgb, 2);
                else c.dots(fromX, floorOf(i - 1), toX, floorOf(i), line.rgb, 3);
            }
            double end = logX(line.log[Math.min(v.sections, line.log.length - 1)]);
            c.oval(end, floorOf(v.sections), 3, 3, 0x12161a);
            c.oval(end, floorOf(v.sections), 2, 2, mix(line.rgb, 0xffffff, .35));
        }
    }

    private static void steps(SceneCanvas c, double t, View v) {
        face(c, STEPS_X, STEPS_Y, STEPS_W, STEPS_H, TIMBER, 3);
        for (int i = 0; i < v.steps.size(); i++) {
            Step step = v.steps.get(i);
            double x = stepX(i, v.steps.size()), w = (double) (STEPS_W - 10) / v.steps.size() - 3;
            boolean on = i == v.chosen;
            c.rect(x, STEPS_Y + 4, w, STEPS_H - 8, on ? 0xffd27a : 0x15181d);
            c.rect(x + 1, STEPS_Y + 5, w - 2, STEPS_H - 10, on ? 0x3a3128 : 0x2a2328);
            // so many sent back for the one that is taken
            for (int k = 0; k < step.parts; k++) c.rect(x + 4 + k % 10 * 3, STEPS_Y + 8 + k / 10 * 4, 2, 3, 0x6fb7d8);
            c.rect(x + w - 30, STEPS_Y + 8, 2, 3, 0xfff0c0);
            double most = w - 8;
            c.rect(x + 4, STEPS_Y + 19, most, 5, 0x15181d);
            c.rect(x + 4, STEPS_Y + 19, most * Math.clamp(step.clean, 0, 1), 5, 0x6fa8ff);
            c.rect(x + 4, STEPS_Y + 27, most, 5, 0x15181d);
            c.rect(x + 4, STEPS_Y + 27, most * Math.clamp(step.slow, 0, 1), 5, 0xff9a3c);
        }
    }

    private RectifyScene() {}
}
