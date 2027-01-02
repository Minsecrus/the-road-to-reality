package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

/**
 * 锅炉界面那幅画：砖座里的火，火上的锅。装了水位计，锅身就剖开看得见水；没装就是一口封死的锅，只在快烧干时看得出不对。
 * 顶上压力表、安全阀、汽管，左边给水泵，右边是水和煤各还够烧多久。只用 JDK，输入是一份 {@link View}。
 */
public final class BoilerScene {
    public static final int DRUM_X = 96, DRUM_Y = 30, DRUM_W = 144, DRUM_H = 62;
    public static final int DIAL_X = 118, DIAL_Y = 15, GLASS_X = 247, GLASS_TOP = 36, GLASS_BOTTOM = 88;
    public static final int LEFT_X = 268, LEFT_Y = 26, LEFT_W = 62, LEFT_H = 48;
    /** 右边两根条画得下多少秒。 */
    private static final double SHOWN_SECONDS = 600;
    private static final int[][] SHELL = {COPPER, {0x1f2124, 0x3a3e42, 0x5b6063, 0x868b8b, 0xb4b6ae}, STEEL};

    /**
     * @param tier    0 铜锅炉，1 铆接熟铁，2 钢水管
     * @param water   水位，满是 1；glass 是装了水位计
     * @param atm     表压，rated 是额定；dial 是装了压力表
     * @param venting 安全阀正在放汽
     * @param pump    装了给水泵；pumping 在抽，badWater 是外面的水喂不得锅
     * @param fire    火有多大，1 是炉排的最大出力；coal 是炉排上有几件燃料
     * @param scale   水垢，0～0.5
     * @param red     锅底烧红了几成：水见底了
     * @param drawing 汽管里走着多少汽
     * @param waterLeft 照这样水还够几秒，不见少、或者看不见水位是 −1；coalLeft 是煤
     * @param danger  照这样下去、或者机器忽然一停，锅会炸
     */
    public record View(int tier, double water, boolean glass, double atm, double rated, boolean dial, boolean valve, boolean venting, boolean pump, boolean pumping, boolean badWater,
            boolean lit, double fire, double coal, double scale, boolean boiling, double red, double drawing, double waterLeft, double coalLeft, boolean danger) {}

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        setting(c);
        fire(c, t, v);
        pump(c, t, v);
        drum(c, t, v);
        top(c, t, v);
        glass(c, t, v);
        left(c, t, v);
    }

    // ---- 砖座和火

    private static void setting(SceneCanvas c) {
        c.seed(77);
        c.rect(88, 86, 160, 60, 0x3b2422);
        for (int row = 0; row < 5; row++) for (int x = 88 - row % 2 * 13; x < 248; x += 27) {
            int left = Math.max(88, x), right = Math.min(248, x + 26);
            if (right - left > 3) brick(c, left, 86 + row * 12, right - left, 12, c.pick(BRICKS));
        }
        face(c, 86, 90, 164, 5, IRON, 1);
        arch(c, 112, 98, 112, 48, 0xb56039);
        arch(c, 114, 100, 108, 46, 0x402021);
        arch(c, 117, 102, 102, 44, 0x1d1419);
    }

    private static void fire(SceneCanvas c, double t, View v) {
        c.push();
        c.clip(117, 99, 102, 44);
        if (v.lit) {
            double big = .45 + .55 * Math.clamp(v.fire, 0, 1);
            c.push();
            c.translate(168 - 180, 4 + 134 * (1 - big));
            c.scale(1, big);
            SceneArt.fire(c, t, v.fire > .6);
            c.pop();
        }
        int lumps = (int) Math.min(18, Math.ceil(v.coal));
        c.seed(58);
        for (int i = 0; i < lumps; i++) rock(c, 126 + i % 9 * 10.5 + c.random(-1, 1), 138 - i / 9 * 6, 5, v.lit ? i % 3 == 0 ? EMBER : new int[] {0x321622, 0x632324, 0xc03919, 0xffab29} : COAL);
        if (lumps == 0 && !v.lit) c.dotBox(124, 128, 88, 12, HINT);
        c.pop();
        c.rect(114, 142, 108, 2, 0x15151b);
        for (int x = 119; x < 216; x += 14) c.rect(x, 142, 9, 1, 0x3a4048);
    }

    // ---- 锅身

    private static void drum(SceneCanvas c, double t, View v) {
        int[] p = SHELL[v.tier];
        int x = DRUM_X, y = DRUM_Y, w = DRUM_W, h = DRUM_H;
        for (int row = 0; row < h; row++) { // round shoulders, a flat belly over the fire
            double in = v.tier == 0 ? Math.max(0, 26 - Math.sqrt(Math.max(0, 26 * 26 - Math.pow(Math.max(0, 26 - row), 2)))) * 1.4 : Math.max(0, 7 - row) + Math.max(0, row - h + 8);
            double f = row / (double) h;
            int shade = row == 0 ? 0 : f < .1 ? 3 : f < .2 ? 4 : f < .45 ? 3 : f < .78 ? 2 : 1;
            c.rect(x + in, y + row, w - 2 * in, 1, p[0]);
            c.rect(x + in + 1, y + row, w - 2 * in - 2, 1, p[shade]);
        }
        for (int at : v.tier == 0 ? new int[] {30, 72, 114} : new int[] {12, 46, 72, 98, 132}) { // riveted laps
            c.rect(x + at, y + 3, 2, h - 6, p[1]);
            for (int row = 8; row < h - 4; row += 6) {
                c.rect(x + at - 3, y + row, 2, 2, p[4]);
                c.rect(x + at + 3, y + row, 2, 2, p[4]);
            }
        }
        if (v.glass) inside(c, t, v, p);
        if (v.red > 0) { // the crown with no water on it goes red first
            c.faded(.35 + .55 * v.red, () -> c.rect(x + 12, y + h - 9, w - 24, 7, Pal.fire(950 + 250 * v.red)));
            c.glow(x + w / 2.0, y + h - 4, 62, 0xff3a10, .55 * v.red);
            for (int i = 0; i < 5; i++) { // steam spits from the laps
                int puff = i;
                double z = (t * 14 + i * 5) % 16;
                c.faded(.7 * (1 - z / 16), () -> c.oval(x + 20 + puff * 26 + z * .4, y + 6 - z, 2, 2, 0xe8e4dc));
            }
        }
    }

    /** 剖开的锅：底下一层垢，上面是水，开了翻泡，再上面是汽。 */
    private static void inside(SceneCanvas c, double t, View v, int[] p) {
        int x = DRUM_X + 16, y = DRUM_Y + 10, w = DRUM_W - 32, h = DRUM_H - 20;
        c.rect(x - 2, y - 2, w + 4, h + 4, p[0]);
        c.rect(x - 1, y - 1, w + 2, h + 2, p[4]);
        c.rect(x, y, w, h, 0x1c2226);
        for (int i = 0; i < 5; i++) c.rect(x, y + i * 9, w, 1, 0x232b30);
        double deep = Math.round((h - 1) * Math.clamp(v.water, 0, 1)), surface = y + h - deep;
        if (v.atm > 0) c.faded(.12 + .3 * Math.clamp(v.atm / v.rated, 0, 1.3), () -> c.rect(x, y, w, h - deep, 0xe6ecec));
        if (deep >= 1) {
            c.rect(x, surface, w, deep, 0x1f5a74);
            c.rect(x, surface + deep * .5, w, deep * .5, 0x184a62);
            for (int i = 0; i < w; i += 2) c.rect(x + i, surface + (v.boiling ? Math.round(Math.sin(t * 9 + i * .7)) : 0), 2, 1, 0x86c6d8);
            c.seed(19);
            for (int i = 0; v.boiling && i < 26; i++) {
                double from = c.random(0, w - 3), rise = (t * (9 + i % 5 * 3) + i * 7) % Math.max(2, deep);
                c.rect(x + from, y + h - 2 - rise, 2, 2, i % 3 == 0 ? 0xcfeaf0 : 0x6fb2c8);
            }
        }
        double crust = Math.min(7, v.scale * 16);
        if (crust > .3) {
            c.seed(41);
            for (int i = 0; i < w; i += 3) c.rect(x + i, y + h - Math.ceil(crust) + c.random(0, 1), 3, Math.ceil(crust), c.pick(0xd8cfbc, 0xc4b9a4, 0xe9e2d2));
        }
        if (v.scale > .1) for (int i = 0; i < v.scale * 40; i++) c.rect(x + c.random(0, 1) * (w - 2), y + h - c.random(3, 30), 2, 2, 0xcfc5b2);
        // where the feed pump cuts in, and the least that is safe
        c.dots(x, y + h * .5, x + w, y + h * .5, 0xa9c4cc, 6);
        c.dots(x, y + h - 5, x + w, y + h - 5, 0xff8a5a, 3);
    }

    // ---- 顶上：压力表、安全阀、汽管

    private static void top(SceneCanvas c, double t, View v) {
        c.rect(DIAL_X - 2, DIAL_Y + 11, 5, 12, BRASS[1]);
        if (v.dial) {
            c.oval(DIAL_X, DIAL_Y, 13, 13, BRASS[0]);
            c.oval(DIAL_X, DIAL_Y, 12, 12, BRASS[3]);
            c.oval(DIAL_X, DIAL_Y, 10, 10, 0xf4eedb);
            for (int i = 0; i <= 8; i++) {
                double a = Math.toRadians(-135 + 270 * i / 8.0);
                c.rect(DIAL_X + Math.sin(a) * 8.4, DIAL_Y - Math.cos(a) * 8.4, 1, 1, i >= 4 ? 0xb03428 : 0x3a3533); // the rated pressure stands straight up, red beyond
            }
            double a = Math.toRadians(-135 + 270 * Math.clamp(v.atm / (2 * v.rated), 0, 1) + (v.lit && v.atm > 0 ? Math.sin(t * 7) : 0));
            c.line(DIAL_X, DIAL_Y, DIAL_X + Math.sin(a) * 7, DIAL_Y - Math.cos(a) * 7, 0xb03428, 1);
            pin(c, DIAL_X, DIAL_Y, BRASS, 1);
        } else {
            c.faded(.4, () -> c.oval(DIAL_X, DIAL_Y, 12, 12, BRASS[2]));
            c.dotBox(DIAL_X - 13, DIAL_Y - 13, 26, 26, HINT);
        }
        Runnable valve = () -> {
            c.rect(165, 16, 8, 15, BRASS[1]);
            c.rect(166, 16, 4, 15, BRASS[3]);
            face(c, 162, 12 - (v.venting ? 2 : 0), 14, 5, BRASS, 1);
            c.line(168, 11 - (v.venting ? 2 : 0), 196, 13 - (v.venting ? 5 : 0), IRON[3], 2);
            c.oval(195, 17 - (v.venting ? 5 : 0), 5, 5, IRON[0]);
            c.oval(195, 17 - (v.venting ? 5 : 0), 4, 4, IRON[2]);
            c.oval(194, 15 - (v.venting ? 5 : 0), 1, 1, IRON[4]);
        };
        if (v.valve) valve.run(); else {
            c.faded(.4, valve);
            c.dotBox(160, 6, 42, 24, v.danger && Math.floor(t * 2.4) % 2 == 0 ? 0xff6b57 : HINT);
        }
        if (v.venting) for (int i = 0; i < 9; i++) {
            double z = (t * 40 + i * 3.4) % 22;
            c.faded(.85 * (1 - z / 22), () -> c.oval(168 + z * .5, 12 - z, 2 + z * .2, 2 + z * .15, 0xf2efe8));
        }
        band(c, 216, 16, 8, 16, IRON, true); // the steam pipe to the engine
        band(c, 216, 12, 44, 8, IRON, false);
        face(c, 232, 10, 5, 12, BRASS, 1);
        if (v.drawing > 0) for (int i = 0; i < 4; i++) {
            double x = 226 + (t * 26 * (.4 + v.drawing) + i * 9) % 34;
            c.rect(x, 15, 4, 2, 0xf2efe8);
        }
    }

    private static void glass(SceneCanvas c, double t, View v) {
        int x = GLASS_X, h = GLASS_BOTTOM - GLASS_TOP;
        if (!v.glass) {
            c.faded(.4, () -> c.rect(x - 2, GLASS_TOP, 7, h, 0x9fb7bd));
            c.dotBox(x - 5, GLASS_TOP - 5, 13, h + 10, HINT);
            return;
        }
        face(c, x - 7, GLASS_TOP - 5, 15, 6, BRASS, 1);
        face(c, x - 7, GLASS_BOTTOM, 15, 6, BRASS, 1);
        c.rect(x - 2, GLASS_TOP + 1, 7, h - 1, 0x20292d);
        double deep = (h - 1) * Math.clamp(v.water, 0, 1);
        c.rect(x - 1, GLASS_BOTTOM - deep, 5, deep, v.water < .12 ? 0xc8563a : 0x3f93b4);
        if (deep >= 1) c.rect(x - 1, GLASS_BOTTOM - deep + (v.boiling ? Math.round(Math.sin(t * 6) * .6) : 0), 5, 1, 0xbfe6f0);
        c.rect(x - 1, GLASS_TOP + 1, 1, h - 1, 0x8fb0b8);
        for (int i = 1; i < 10; i++) c.rect(x + 6, GLASS_BOTTOM - h * i / 10, i % 5 == 0 ? 4 : 2, 1, 0xe6d9b8);
    }

    // ---- 给水泵

    private static void pump(SceneCanvas c, double t, View v) {
        Runnable all = () -> {
            double beat = v.pumping && !v.badWater ? Math.sin(t * 6) * 3 : 0;
            band(c, 42, 74, 7, 32, IRON, true);
            band(c, 42, 70, 60, 7, IRON, false);
            face(c, 24, 126, 50, 8, IRON);
            band(c, 32, 100, 27, 27, STEEL, true);
            face(c, 29, 97, 33, 5, BRASS, 1);
            c.rect(20, 110 + beat, 12, 3, IRON[3]);
            face(c, 14, 105 + beat, 8, 13, BRASS, 1);
            band(c, 42, 133, 7, 14, IRON, true);
            pin(c, 45, 112, BRASS, 3);
        };
        if (v.pump) all.run(); else {
            c.faded(.34, all);
            c.dotBox(13, 94, 64, 42, HINT);
        }
        c.oval(45, 145, 26, 3, v.pump ? v.badWater ? 0x4f6b3a : 0x2c6a84 : 0x36211f);
        if (v.pump) c.rect(30, 144, 18, 1, v.badWater ? 0x8ea35c : 0x86c6d8);
        if (v.pump && v.pumping && !v.badWater) for (int i = 0; i < 3; i++) c.rect(52 + (t * 30 + i * 15) % 44, 73, 4, 2, 0x9fd6e6);
        if (v.pump && v.pumping && v.badWater) { // it wants to run and will not draw this
            c.line(38, 138, 52, 150, 0xff6b57, 2);
            c.line(52, 138, 38, 150, 0xff6b57, 2);
        }
    }

    // ---- 水和煤各还够多久

    private static void left(SceneCanvas c, double t, View v) {
        panel(c, LEFT_X, LEFT_Y, LEFT_W, LEFT_H, TIMBER);
        c.rect(LEFT_X + 4, LEFT_Y + 10, LEFT_W - 8, LEFT_H - 20, 0x3c2620);
        int x = LEFT_X + 7, y = LEFT_Y + 15;
        c.poly(0x3f93b4, x + 3, y - 3, x + 6, y + 2, x + 5, y + 5, x + 1, y + 5, x, y + 2);
        c.rect(x + 1, y + 2, 1, 2, 0xbfe6f0);
        bar(c, t, x + 11, y - 1, v.glass ? v.waterLeft : Double.NaN, 0x3f93b4, 0x86c6d8);
        rock(c, x + 3, y + 16, 4, COAL);
        bar(c, t, x + 11, y + 13, v.coalLeft, 0xc2521e, 0xffae31);
        for (int i = 0; i <= 5; i++) c.rect(x + 11 + i * 7.6, y + 9, 1, 2, 0xa98560); // every two minutes
    }

    /** 一根条：多长是还够几秒，满了就是够久。NaN 是看不见，画成空的虚线框。 */
    private static void bar(SceneCanvas c, double t, int x, int y, double seconds, int dark, int light) {
        int w = 38;
        if (Double.isNaN(seconds)) {
            c.dotBox(x, y, w, 6, 0x8a6d58);
            return;
        }
        c.rect(x, y, w, 7, 0x1d1419);
        double share = seconds < 0 ? 1 : Math.clamp(seconds / SHOWN_SECONDS, 0, 1);
        boolean soon = seconds >= 0 && seconds < 60;
        if (soon && Math.floor(t * 2.4) % 2 == 0) c.dotBox(x - 1, y - 1, w + 1, 8, 0xff6b57);
        c.rect(x + 1, y + 1, Math.max(seconds == 0 ? 0 : 1, (w - 2) * share), 5, soon ? 0xff6b57 : dark);
        c.rect(x + 1, y + 1, Math.max(seconds == 0 ? 0 : 1, (w - 2) * share), 1, light);
    }

    private BoilerScene() {}
}
