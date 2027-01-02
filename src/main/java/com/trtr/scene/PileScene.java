package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

/**
 * 反应堆控制台。左边是剖开的石墨堆：孔道里的燃料越热越亮，控制棒插到哪里画到哪里；旁边是风机和它吹的锅炉。右边是台面：
 * 功率表、燃料温度表，底下两条是一本账，上面那条是多出来的中子，下面那条是谁吃掉了它们（控制棒、氙、热），一样长就稳住。
 * 最底下一条是往后二十分钟：功率、氙、燃料温度；红线是冷却这会儿没了会怎样。只用 JDK，输入是一份 {@link View}。
 */
public final class PileScene {
    /**
     * 堆和它周围。
     *
     * @param wide    剖面几格宽，tall 是几格高
     * @param loaded  孔道装满几成
     * @param drives  几根控制棒，drawn 是提起几成
     * @param fans    几台风机，speed 是转到几成
     * @param boiler  有没有锅炉，water 是水剩几成
     */
    public record Pile(int wide, int tall, double loaded, int drives, double drawn, int fans, double speed, boolean boiler, double water) {}

    /**
     * 台面上的。watts 是功率，看不见中子时是 0；excess 是控制棒全提起、又冷又没有毒时多出来的，rods、xenon、heat 是各吃掉多少，allRods 是棒全插下去吃得掉多少。
     *
     * @param set     定在第几档，slide 是手正捏着的那一档（没捏是 −1），stops 是一共几档
     */
    public record Desk(boolean live, double watts, double target, double fuelK, double excess, double rods, double allRods, double xenon, double heat, int set, int slide, int stops, boolean tripped, boolean source) {}

    /** 往后的一点。lostK 是冷却没了的话燃料几度。 */
    public record Point(double watts, double xenon, double fuelK, double lostK, boolean tripped) {}

    public record View(Pile pile, Desk desk, List<Point> curve, double tripK, double damageK, double visibleWatts) {}

    public static final int PILE_X = 14, PILE_Y = 20, PILE_W = 92, PILE_H = 80, FAN_X = 110, FAN_Y = 56, FAN_W = 76, FAN_H = 46, DESK_X = 192, DESK_Y = 3, DESK_W = 140, DESK_H = 99;
    public static final int SLIDE_X = DESK_X + 7, SLIDE_Y = DESK_Y + 82, SLIDE_W = 126, SCRAM_X = DESK_X + 118, SCRAM_Y = DESK_Y + 21, LEDGER_X = DESK_X + 7, LEDGER_Y = DESK_Y + 45, LEDGER_W = 126, LEDGER_H = 24, SOURCE_X = DESK_X + 109, SOURCE_Y = DESK_Y + 36;
    public static final int CHART_X = 12, CHART_Y = 106, CHART_W = 320, CHART_H = 42, LANE_X = CHART_X + 6, LANE_W = CHART_W - 12;
    private static final int POWER_Y = CHART_Y + 4, POWER_H = 13, XENON_Y = POWER_Y + POWER_H + 1, XENON_H = 6, HEAT_Y = XENON_Y + XENON_H + 1, HEAT_H = 14;

    private static final int[] GRAPHITE = {0x15161b, 0x2a2c33, 0x3a3d46, 0x4b4f5a};
    private static final int XENON = 0xb58cff, ROD = 0x9fb0b6, WARM = 0xff9a4a, SPARE = 0x7ad08a, LOST = 0xff4a3a;

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        pile(c, t, v);
        cooling(c, t, v);
        desk(c, t, v);
        chart(c, v);
    }

    private static int glow(double kelvin) {
        return kelvin < 420 ? 0x59636b : mix(0x6b5a55, fire(Math.min(1400, kelvin + 330)), Math.clamp((kelvin - 420) / 260, 0, 1));
    }

    private static void pile(SceneCanvas c, double t, View v) {
        Pile p = v.pile;
        c.rect(PILE_X - 2, PILE_Y + PILE_H - 2, PILE_W + 4, 4, 0x2a2328);
        if (p.wide <= 0) {
            c.dotBox(PILE_X, PILE_Y, PILE_W, PILE_H - 2, HINT);
            return;
        }
        int wide = Math.min(13, p.wide), tall = Math.min(11, p.tall);
        double cell = Math.min((double) PILE_W / wide, (double) (PILE_H - 2) / tall), x0 = PILE_X + (PILE_W - cell * wide) / 2, y0 = PILE_Y + PILE_H - 2 - cell * tall;
        for (int row = 0; row < tall; row++) for (int col = 0; col < wide; col++) {
            double x = x0 + col * cell, y = y0 + row * cell;
            c.rect(x, y, cell, cell, GRAPHITE[0]);
            c.rect(x, y, cell - 1, cell - 1, GRAPHITE[1 + (row * 3 + col) % 3]);
            c.rect(x, y, cell - 1, 1, GRAPHITE[3]);
        }
        boolean burning = v.desk.watts > v.visibleWatts;
        int holes = 0, most = (wide / 2) * (tall / 2);
        for (int row = 1; row < tall; row += 2) for (int col = 1; col < wide; col += 2) {
            double x = x0 + (col + .5) * cell - .5, y = y0 + (row + .5) * cell - .5, r = Math.max(2, cell * .36);
            c.oval(x, y, r, r, 0x0b0b0e);
            if (holes++ < Math.round(p.loaded * most)) c.oval(x, y, r - 1, r - 1, glow(v.desk.fuelK));
        }
        if (burning) c.glow(x0 + cell * wide / 2, y0 + cell * tall / 2, 54, v.desk.fuelK > 520 ? fire(Math.min(1400, v.desk.fuelK + 330)) : 0x6fb0ff, .15 + .35 * Math.clamp(Math.log10(v.desk.watts / v.visibleWatts) / 10, 0, 1));
        int shown = Math.min(wide / 2, Math.max(0, p.drives));
        for (int i = 0; i < shown; i++) { // rods between the rows of channels, hanging from their drives
            double x = x0 + (2 * i + 2 + (wide / 2 - shown) / 2 * 2) * cell + cell / 2 - 2, deep = (1 - p.drawn) * cell * tall;
            if (x > x0 + cell * wide - 3) x = x0 + cell * wide - 6;
            c.rect(x - 1, y0, 6, cell * tall, 0x0b0b0e);
            c.rect(x + 1, y0 - 12, 2, 13 + deep - 1, 0x586970);
            if (deep > .5) band(c, x, y0 + Math.max(0, deep - cell * tall), 4, Math.min(deep, cell * tall), STEEL, true);
            face(c, x - 2, y0 - 14, 9, 9, IRON, 1);
            c.rect(x + 1, y0 - 11, 2, 2, v.desk.tripped || !v.desk.live ? 0xd2452e : 0x6fe08e);
        }
    }

    private static void cooling(SceneCanvas c, double t, View v) {
        Pile p = v.pile;
        // the duct from the pile, the blower, the boiler
        c.rect(FAN_X - 4, FAN_Y + 26, 34, 9, 0x172029);
        c.rect(FAN_X - 4, FAN_Y + 27, 34, 7, 0x3b4f5b);
        if (p.fans <= 0) {
            c.dotBox(FAN_X + 2, FAN_Y + 14, 28, 30, HINT);
        } else {
            for (int i = 0; p.speed > .05 && i < 5; i++) c.rect(FAN_X - 3 + (t * 40 * p.speed + i * 7) % 30, FAN_Y + 28 + i % 3 * 2, 5, 1, v.desk.fuelK > 420 ? 0xffb070 : 0xabc4cc);
            c.oval(FAN_X + 16, FAN_Y + 30, 15, 15, 0x172029);
            c.oval(FAN_X + 16, FAN_Y + 30, 14, 14, IRON[2]);
            c.oval(FAN_X + 16, FAN_Y + 30, 11, 11, 0x15181d);
            for (int i = 0; i < 6; i++) {
                double a = t * 9 * p.speed + i * Math.PI / 3;
                c.line(FAN_X + 16, FAN_Y + 30, FAN_X + 16 + Math.cos(a) * 9, FAN_Y + 30 + Math.sin(a) * 9, 0xb9c8cc, 2);
            }
            c.oval(FAN_X + 16, FAN_Y + 30, 2, 2, BRASS[3]);
        }
        if (!p.boiler) {
            c.dotBox(FAN_X + 38, FAN_Y + 4, 34, 40, HINT);
            return;
        }
        int x = FAN_X + 38, y = FAN_Y + 2, w = 36, h = 42;
        c.rect(FAN_X + 29, FAN_Y + 27, 12, 7, 0x3b4f5b);
        face(c, x, y, w, h, IRON, 3);
        c.rect(x + 5, y + 5, w - 10, h - 10, 0x14181d);
        double high = (h - 10) * Math.clamp(p.water, 0, 1);
        c.rect(x + 5, y + h - 5 - high, w - 10, high, 0x3f7fa8);
        if (high > 1) c.rect(x + 5, y + h - 5 - high, w - 10, 1, 0xa8d8ec);
        else for (int i = 0; i < 3; i++) c.line(x + 9 + i * 8, y + h - 9, x + 12 + i * 8, y + h - 6, LOST);
        for (int i = 0; high > 4 && v.desk.fuelK > 420 && i < 7; i++) {
            double rise = (t * .9 + i * .29) % 1;
            c.oval(x + 9 + i * 29 % (w - 18), y + h - 7 - rise * (high - 3), 1 + rise, 1 + rise, 0xcfeaf4);
        }
    }

    private static void desk(SceneCanvas c, double t, View v) {
        Desk d = v.desk;
        face(c, DESK_X, DESK_Y, DESK_W, DESK_H, PanelArt.ENAMEL, 3);
        double power = d.live && d.watts > v.visibleWatts ? Math.log10(d.watts / v.visibleWatts) / 10 : Double.NaN, want = d.target <= 0 ? Double.NaN : Math.log10(d.target / v.visibleWatts) / 10;
        PanelArt.dial(c, DESK_X + 25, DESK_Y + 22, 17, 0, 10, d.live ? power : Double.NaN, want);
        PanelArt.dial(c, DESK_X + 68, DESK_Y + 22, 17, 0, 10, d.live ? (d.fuelK - 273) / 1000 : Double.NaN, (v.tripK - 273) / 1000);
        c.glow(DESK_X + 25, DESK_Y + 31, 5, 0x8fb8ff, .35);
        star(c, DESK_X + 25, DESK_Y + 30);
        flame(c, DESK_X + 68, DESK_Y + 30);
        // the big red button; lit when the rods are down
        face(c, SCRAM_X - 13, SCRAM_Y - 14, 27, 27, new int[] {0x2a2408, 0xb08a1a, 0xe0b62c, 0xf0cc4a, 0xffe58a}, 2);
        c.oval(SCRAM_X, SCRAM_Y + 1, 10, 10, 0x3a0d0a);
        c.oval(SCRAM_X, SCRAM_Y + (d.tripped ? 1 : -1), 9, 9, 0xb32a1c);
        c.oval(SCRAM_X - 1, SCRAM_Y + (d.tripped ? 0 : -3), 6, 5, d.tripped ? 0xff8a6a : 0xd8503a);
        if (d.tripped) c.glow(SCRAM_X, SCRAM_Y, 24, 0xff5a3a, .5 + .3 * Math.sin(t * 5));
        // the neutron source
        c.rect(SOURCE_X - 1, SOURCE_Y + 1, 20, 7, 0x15181d);
        if (d.source) band(c, SOURCE_X + 1, SOURCE_Y + 2, 16, 5, BRASS, false);
        else c.dotBox(SOURCE_X, SOURCE_Y + 2, 17, 4, HINT);
        ledger(c, d);
        PanelArt.slide(c, SLIDE_X, SLIDE_Y, SLIDE_W, d.stops, d.slide >= 0 ? d.slide : d.set);
        if (d.slide >= 0 && d.slide != d.set) c.rect(PanelArt.stop(SLIDE_X, SLIDE_W, d.stops, d.set), SLIDE_Y - 2, 1, 14, 0xfff0c0);
    }

    private static void star(SceneCanvas c, double x, double y) {
        for (int i = 0; i < 3; i++) c.line(x - Math.cos(i * Math.PI / 3) * 3, y - Math.sin(i * Math.PI / 3) * 3, x + Math.cos(i * Math.PI / 3) * 3, y + Math.sin(i * Math.PI / 3) * 3, 0x35506b);
    }

    private static void flame(SceneCanvas c, double x, double y) {
        c.poly(0xc8481e, x - 3, y + 3, x - 3, y, x, y - 4, x + 3, y, x + 3, y + 3);
        c.rect(x - 1, y, 2, 3, 0xffc24a);
    }

    /** 一本账：上条是多出来的，下条是吃掉的。虚框是控制棒全插下去吃得掉多少。 */
    private static void ledger(SceneCanvas c, Desk d) {
        c.rect(LEDGER_X, LEDGER_Y, LEDGER_W, LEDGER_H, 0x15181d);
        double eaten = d.rods + d.xenon + d.heat, full = Math.max(.02, Math.max(Math.max(d.excess, eaten), d.allRods) * 1.05), k = (LEDGER_W - 6) / full;
        int x = LEDGER_X + 3, top = LEDGER_Y + 3, low = LEDGER_Y + 13;
        if (d.excess > 0) bar(c, x, top, d.excess * k, SPARE);
        else c.dotBox(x, top, 20, 7, LOST);
        double at = x;
        for (double[] each : new double[][] {{d.rods, ROD}, {d.xenon, XENON}, {d.heat, WARM}}) {
            double wide = Math.max(0, each[0] * k);
            if (wide >= .5) bar(c, at, low, wide, (int) each[1]);
            at += wide;
        }
        c.dotBox(x, low, Math.max(3, d.allRods * k), 7, 0xc8d4d8);
        if (d.excess > 0) c.rect(x + d.excess * k, LEDGER_Y + 1, 1, LEDGER_H - 2, 0xfff6d0);
    }

    private static void bar(SceneCanvas c, double x, double y, double w, int rgb) {
        c.rect(x, y, w, 8, mix(rgb, 0x000000, .35));
        c.rect(x, y, w, 7, rgb);
        c.rect(x, y, w, 1, mix(rgb, 0xffffff, .5));
    }

    private static double heatY(double kelvin) {
        return HEAT_Y + HEAT_H - Math.clamp((kelvin - 293) / 800, 0, 1) * HEAT_H;
    }

    private static double powerY(double watts, double visible) {
        return POWER_Y + POWER_H - Math.clamp(Math.log10(Math.max(1e-9, watts / visible)) / 10.2, 0, 1) * POWER_H;
    }

    public static double pointX(double share) {
        return LANE_X + LANE_W * share;
    }

    private static void chart(SceneCanvas c, View v) {
        face(c, CHART_X, CHART_Y, CHART_W, CHART_H, BRASS, 3);
        c.rect(CHART_X + 4, CHART_Y + 3, CHART_W - 8, CHART_H - 6, 0x1c171b);
        c.rect(LANE_X, POWER_Y, LANE_W, POWER_H, 0x22303a);
        c.rect(LANE_X, XENON_Y, LANE_W, XENON_H, 0x241f2e);
        c.rect(LANE_X, HEAT_Y, LANE_W, HEAT_H, 0x2e2422);
        c.rect(LANE_X, HEAT_Y, LANE_W, heatY(v.damageK) - HEAT_Y, 0x5a1e18);
        for (int i = 1; i < 4; i++) c.rect(LANE_X + LANE_W * i / 4.0, POWER_Y, 1, HEAT_Y + HEAT_H - POWER_Y, 0x3a3338); // five minutes each
        int n = v.curve.size();
        if (n == 0) return;
        if (v.desk.target > 0) c.dots(LANE_X, powerY(v.desk.target, v.visibleWatts), LANE_X + LANE_W, powerY(v.desk.target, v.visibleWatts), 0xffd27a, 5);
        c.dots(LANE_X, heatY(v.tripK), LANE_X + LANE_W, heatY(v.tripK), 0xffe0b0, 5);
        double lastP = Double.NaN, lastH = Double.NaN, lastL = Double.NaN;
        for (int i = 0; i < LANE_W; i++) {
            Point point = v.curve.get((int) Math.round((double) i / (LANE_W - 1) * (n - 1)));
            int x = LANE_X + i;
            double xenon = Math.clamp(point.xenon / 1.2, 0, 1) * XENON_H;
            c.rect(x, XENON_Y + XENON_H - xenon, 1, xenon, XENON);
            double l = Math.round(heatY(point.lostK)), h = Math.round(heatY(point.fuelK)), p = Math.round(powerY(point.watts, v.visibleWatts));
            lastL = stroke(c, x, l, lastL, i % 3 == 2 ? mix(LOST, 0x1c171b, .6) : LOST);
            lastH = stroke(c, x, h, lastH, 0xffc68a);
            lastP = stroke(c, x, p, lastP, point.tripped ? 0x8b909c : point.watts <= v.visibleWatts ? 0x5f7f92 : 0xe9fbff);
        }
    }

    private static double stroke(SceneCanvas c, int x, double y, double last, int rgb) {
        double from = Double.isNaN(last) ? y : last;
        c.rect(x, Math.min(y, from), 1, Math.abs(y - from) + 1, rgb);
        return y;
    }

    private PileScene() {}
}
