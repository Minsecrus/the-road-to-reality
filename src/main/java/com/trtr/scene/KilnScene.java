package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

/** 陶窑界面那幅画：窑膛里四格坯料原位烧成，下面是火膛和灰，左边烟囱，右边火色标尺和风门。只用 JDK，输入是一份 {@link View}。 */
public final class KilnScene {
    /** 风门的四档，由关到开；{@link #NO_DAMPER} 是没装。 */
    public static final int NO_DAMPER = -1, WIDE_OPEN = 3;
    /** 四格窑位的中心，和界面里点得到的那一块的左上角。 */
    public static final int[][] SLOTS = {{121, 29}, {199, 29}, {121, 73}, {199, 73}};
    public static final int SLOT_X = 84, SLOT_Y = 10, SLOT_DX = 78, SLOT_DY = 44, SLOT_W = 74, SLOT_H = 38;
    public static final int SCALE_X = 266, SCALE_TOP = 10, SCALE_BOTTOM = 138;
    /** 火膛里画得下这么多根木柴、这么多块木炭；再多看数字。 */
    private static final int LOGS = 6, LUMPS = 8;
    private static final int[] GHOST = COAL_GHOST;
    private static final int[][] CHIMNEY = {{0x512928, 0x925039, 0xbf7451, 0xa85b3a}, {0x5e302a, 0x874031, 0xbf6443, 0x9e4b35}, {0x6c322a, 0xa94c32, 0xcd6c3e, 0xa45c37}};

    /** 一件东西画成什么形状。PICTURE 是物品自己的贴图，别的是这里画的。 */
    public enum Shape {
        JAR, CRUCIBLE, BRICKS, MOLD_SWORD, MOLD_AXE, MOLD_INGOT, PICTURE
    }

    /** 一件东西的样子。picture 是 16×16 的 0xAARRGGBB，只有 PICTURE 用。 */
    public record Look(Shape shape, int[] colours, int[] picture) {
        public static Look raw(Shape shape) {
            return new Look(shape, RAW, null);
        }

        public static Look fired(Shape shape) {
            return new Look(shape, FIRED, null);
        }

        public static Look picture(int[] pixels) {
            return new Look(Shape.PICTURE, RAW, pixels);
        }
    }

    /**
     * 一格里的东西。
     *
     * @param next    烧成以后的样子，已经烧成的是 null
     * @param baked   保温走了几成
     * @param count   几件
     * @param cracked 露出裂纹：再掏就要裂了
     */
    public record Ware(Look now, Look next, double baked, int count, boolean cracked) {}

    /**
     * 画一帧要的全部。
     *
     * @param kelvin      窑温
     * @param burning     火着着
     * @param bright      烧的是木炭，或者风门全开：火更亮
     * @param ash         攒下的灰，按份算，可以是小数
     * @param air         风量，没装风门是 1
     * @param damper      风门在哪一档，{@link #NO_DAMPER} 是没装
     * @param wares       四格，空的是 null
     * @param ghost       拿在手上、指着的坯料，会落在 ghostSlot
     * @param shards      裂下来的碎砖落在哪一格，没有是 −1
     * @param missing     还缺几份燃料；missingWood 说缺的是木柴还是木炭
     * @param needs       工艺要的火色，K
     * @param reach       照现在的备料能烧到多热，没有是 0
     * @param moreChimney 描出还能加的那一节烟囱
     */
    public record View(double kelvin, boolean burning, boolean bright, int firewood, int charcoal, double ash, int chimney, double air, int damper,
            List<Ware> wares, Look ghost, int ghostSlot, int shards, int missing, boolean missingWood, double[] needs, double reach, boolean moreChimney) {}

    public static void paint(SceneCanvas c, View v, double t) {
        double kelvin = v.kelvin, heat = Math.clamp((kelvin - 720) / 520, 0, 1);
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        chimney(c, v, t);
        body(c, v, t, heat);
        for (int slot = 0; slot < SLOTS.length; slot++) shelf(c, v, slot, heat);
        hearth(c, v, t, heat);
        fireScale(c, t, SCALE_X, SCALE_TOP, SCALE_BOTTOM, kelvin, v.reach, v.needs);
        damper(c, v);
    }

    // ---- 烟囱：砌了几节画几节

    private static void chimney(SceneCanvas c, View v, double t) {
        c.seed(40);
        c.rect(30, 84, 36, 13, 0x2b1b1e);
        brick(c, 30, 84, 35, 12, CHIMNEY[0]);
        face(c, 16, 93, 34, 6, IRON);
        for (int i = 0; i < 3; i++) {
            int y = 67 - 27 * i;
            if (i < v.chimney) {
                for (int row = 0; row < 3; row++) {
                    for (int column = 0; column < 2; column++) {
                        brick(c, (column == 1 ? 34 : 18) - row % 2, y + 9 * row, (column == 1 ? 14 : 15) + row % 2, 9, CHIMNEY[(row + column + i) % 3]);
                    }
                }
                face(c, 16, y - 1, 34, 3, IRON, 1);
            } else if (i == v.chimney && v.moreChimney) {
                c.dotBox(17, y, 32, 26, HINT);
            }
        }
        if (v.burning) smoke(c, t, 33, 90 - 27 * v.chimney, v.air < .5, 7);
    }

    // ---- 窑体

    private static void body(SceneCanvas c, View v, double t, double heat) {
        double kelvin = v.kelvin;
        c.seed(1013);
        c.rect(62, 0, 196, 150, 0x3b2422);
        double redden = Math.clamp((kelvin - 900) / 900, 0, .4);
        for (int row = 0; row < 10; row++) {
            int y = row * 16 - 2;
            for (int x = 61 - row % 2 * 19; x < 258; x += 38) {
                int left = Math.max(62, x), right = Math.min(x + 37, 258);
                if (right - left <= 3) continue;
                int[] p = c.pick(BRICKS).clone();
                p[1] = mix(p[1], fire(kelvin - 120), redden);
                p[3] = mix(p[3], fire(kelvin - 120), redden);
                brick(c, left, y, right - left, 16, p);
            }
        }
        c.rect(61, 0, 3, 150, 0x301e21);
        c.rect(257, 0, 3, 150, 0x281b1e);
        for (int y : new int[] {10, 98}) {
            for (int x : new int[] {56, 240}) {
                face(c, x, y, 22, 9, IRON);
                pin(c, x + 6, y + 4, IRON, 2);
                pin(c, x + 15, y + 4, IRON, 2);
            }
        }
        arch(c, 72, 2, 176, 97, 0x633024);
        arch(c, 74, 3, 172, 95, 0xdb8145);
        arch(c, 76, 5, 168, 92, 0x9f482b);
        arch(c, 79, 7, 162, 90, 0x562321);
        arch(c, 83, 10, 154, 86, 0x301921);
        arch(c, 87, 13, 146, 82, 0x1a161b);
        int[][] back = {{0x21191b, 0x342025, 0x472223, 0x392326}, {0x26181b, 0x3b1e22, 0x472322, 0x522629}};
        for (int row = 0; row < 5; row++) for (int x = 92 + row % 2 * 14; x < 218; x += 29) brick(c, x, 19 + row * 15, 28, 14, c.pick(back));
        if (heat > 0) {
            int colour = fire(kelvin);
            c.glow(160, 76, 100, colour, .62 * heat);
            c.glow(121, 34, 62, colour, .36 * heat);
            c.glow(199, 34, 62, colour, .36 * heat);
            if (v.burning) {
                for (int x : new int[] {88, 228}) {
                    for (int j = 0; j < 8; j++) {
                        double rise = (t * 7 + j * 17) % 70;
                        if (rise < 58 * heat) c.rect(x + Math.round(2 * Math.sin(t * 4 + j)), 90 - rise, c.random(1, 3), c.random(1, 3), j % 2 == 1 ? 0xffc856 : 0xff7133);
                    }
                }
            }
        }
        int[] plate = hot(new int[] {0x3d2221, 0x633024, 0x9f5532, 0xd57e43, 0xffb965}, kelvin - 120);
        for (int y : new int[] {45, 89}) {
            c.poly(mix(0xb8723f, fire(kelvin), heat * .75), 87, y, 233, y, 243, y + 4, 77, y + 4);
            face(c, 76, y + 3, 168, 8, plate);
            for (int x : new int[] {86, 160, 232}) c.rect(x, y + 5, 1, 5, 0x713829);
        }
    }

    // ---- 一格坯料

    private static void shelf(SceneCanvas c, View v, int slot, double heat) {
        int x = SLOTS[slot][0], y = SLOTS[slot][1];
        Ware ware = v.wares.get(slot);
        c.oval(x, y + 14, 30, 3, mix(0x3a1d1c, fire(v.kelvin), heat * .4));
        if (ware == null) {
            c.rect(x - 22, y + 12, 44, 1, 0x885336);
            if (v.ghost != null && v.ghostSlot == slot) c.faded(.4, () -> draw(c, v.ghost, x, y, 0, 1, GREEN));
        } else {
            if (heat > .05) c.glow(x, y, 33, fire(v.kelvin), .42 * heat);
            draw(c, ware.now, x, y, v.kelvin, ware.count, ware.next == null ? BAKED : GREEN);
            if (ware.next != null && ware.baked > 0) { // half fired: clay colour from the bottom up
                long high = Math.round(44 * ware.baked);
                c.push();
                c.clip(x - 36, y + 16 - high, 72, high);
                draw(c, ware.next, x, y, v.kelvin, ware.count, BAKED);
                c.pop();
            }
            if (ware.cracked) cracks(c, x, y);
        }
        if (v.shards == slot) {
            int[] p = hot(new int[] {0x2c2022, 0x5d3429, 0x8a4b34, 0xac6646, 0xc98a64}, v.kelvin);
            for (int[] at : new int[][] {{-25, 12}, {-9, 14}, {7, 13}, {22, 12}}) {
                c.poly(p[0], x + at[0] - 5, y + at[1] + 2, x + at[0] - 2, y + at[1] - 4, x + at[0] + 4, y + at[1] - 2, x + at[0] + 5, y + at[1] + 2);
                c.poly(p[3], x + at[0] - 3, y + at[1] + 1, x + at[0] - 2, y + at[1] - 3, x + at[0] + 3, y + at[1] - 1, x + at[0] + 3, y + at[1] + 1);
            }
        }
    }

    private static void cracks(SceneCanvas c, int x, int y) {
        for (int[] at : new int[][] {{-15, -12}, {4, -3}, {-6, 6}, {13, 7}}) {
            int u = x + at[0], v = y + at[1];
            c.line(u, v, u + 3, v + 3, 0x1b1113);
            c.line(u + 3, v + 3, u + 1, v + 6, 0x1b1113);
            c.line(u + 3, v + 3, u + 7, v + 4, 0xffd9a0);
        }
    }

    /** 红光最多盖住本色多少：生坯留着泥色，烧到一半才看得出烧到了哪里。 */
    private static final double GREEN = .55, BAKED = .86;

    private static void draw(SceneCanvas c, Look look, int x, int y, double kelvin, int count, double glow) {
        int[] p = hot(look.colours, kelvin, glow);
        switch (look.shape) {
            case JAR -> vessel(c, x, y - 12, 15, p, true);
            case CRUCIBLE -> vessel(c, x, y - 9, 15, p, false);
            case BRICKS -> {
                for (int j = 0; j < 3; j++) bar(c, x - 22 + j % 2 * 4, y + 4 - 9 * j, 42, 10, p);
            }
            case MOLD_SWORD, MOLD_AXE, MOLD_INGOT -> mold(c, look.shape, x - 32, y - 13, p);
            case PICTURE -> {
                // A heap of two or three is drawn as one: the picture behind, shifted and darker.
                for (int behind = Math.min(2, count - 1); behind >= 0; behind--) {
                    picture(c, look.picture, x - 16 + (behind == 1 ? -11 : behind == 2 ? 11 : 0), y - 18 - (behind == 0 ? 0 : 3), kelvin, glow, behind == 0 ? 0 : .28);
                }
            }
        }
    }

    private static void mold(SceneCanvas c, Shape shape, int x, int y, int[] p) {
        int w = 64, h = 29, inner = (int) Math.round(w * .82), left = x + (int) Math.round(w * .09), middle = y + h / 2;
        face(c, x, y, w, h, p, 3);
        switch (shape) {
            case MOLD_SWORD -> blade(c, left, middle, inner, 7, CAVITY);
            case MOLD_AXE -> axeHead(c, left, middle, inner, 5, CAVITY);
            default -> bar(c, left + Math.round(inner * .17), middle - 7, Math.round(inner * .66), 14, CAVITY);
        }
    }

    /** 物品自己的 16×16 贴图放大一倍，热了照样盖上红光。 */
    private static void picture(SceneCanvas c, int[] pixels, int x, int y, double kelvin, double glow, double darker) {
        double share = Math.clamp((kelvin - 760) / 480, 0, glow - .1);
        for (int row = 0; row < 16; row++) {
            for (int column = 0; column < 16; column++) {
                int argb = pixels[row * 16 + column];
                if ((argb >>> 24) < 128) continue;
                int rgb = argb & 0xFFFFFF, light = ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10;
                if (share > 0) rgb = mix(rgb, fire(kelvin + (light - 128) * 2), share);
                c.rect(x + column * 2, y + row * 2, 2, 2, darker > 0 ? mix(rgb, 0x1a1113, darker) : rgb);
            }
        }
    }

    // ---- 火膛和灰

    private static void hearth(SceneCanvas c, View v, double t, double heat) {
        arch(c, 102, 101, 116, 49, 0x692d24);
        arch(c, 104, 102, 112, 48, 0xd7763b);
        arch(c, 106, 104, 108, 46, 0x402021);
        arch(c, 110, 107, 100, 43, 0x23151c);
        c.seed(307);
        if (v.burning) {
            double big = v.air >= 1 ? 1 : v.air >= .7 ? .72 : .42;
            c.push();
            c.translate(153 - 180 * 1.05, 6);
            c.scale(1.05, 1);
            c.clip(120, Math.round(134 - 44 * big), 130, 60);
            c.translate(0, 134 * (1 - big));
            c.scale(1, big);
            fire(c, t, v.bright);
            c.pop();
            if (v.air < .5) smoke(c, t, 160, 122, true, 5);
            c.glow(160, 138, 60, Pal.fire(Math.max(v.kelvin, 1000)), .24 * big);
        } else {
            for (int i = 0; i < 16; i++) rock(c, c.random(116, 182), c.random(139, 142), c.random(2, 4), c.random(0, 1) == 0 ? CINDER : COAL);
            for (int j = 0; heat > .1 && j < 24 * heat; j++) c.rect(c.random(116, 184), c.random(135, 141), c.random(1, 3), 1, 0xff8b26);
        }
        int logs = Math.min(v.firewood, LOGS), lumps = Math.min(v.charcoal, LUMPS);
        for (int j = 0; j < logs; j++) log(c, logX(j), logY(j), 30, 6);
        c.seed(77);
        for (int j = 0; j < lumps; j++) rock(c, lumpX(j), lumpY(j, logs), 5, v.burning ? new int[] {0x321622, 0x632324, 0xc03919, 0xffab29} : COAL);
        if (v.burning && logs > 0) c.glow(147, 130, 42, 0xff7a1e, .4); // the fire licks round what is still to burn
        int from = v.missingWood ? logs : lumps, most = v.missingWood ? LOGS : LUMPS;
        for (int j = from; j < Math.min(from + v.missing, most); j++) { // what is still wanted: the same fuel, see-through
            int at = j;
            c.faded(.5 + .1 * Math.sin(t * 3), () -> {
                if (v.missingWood) log(c, logX(at), logY(at), 30, 6); else rock(c, lumpX(at), lumpY(at, logs), 5, GHOST);
            });
            if (v.missingWood) c.dotBox(logX(j) - 2, logY(j) - 2, 33, 9, HINT); else c.dotBox(lumpX(j) - 6, lumpY(j, logs) - 6, 12, 11, HINT);
        }
        long high = Math.round(Math.clamp(v.ash, 0, 1.6) * 9);
        for (int i = 0; i <= high; i++) {
            long half = Math.round(13 - i * .62);
            c.rect(201 - half, 141 - i, half * 2, 1, i == high ? 0xd5cdc4 : i % 3 != 0 ? 0x9d948c : 0xaba299);
        }
        for (int i = 0; v.ash >= 1 && i < 9; i++) c.rect(c.random(192, 210), c.random(141 - high + 2, 140), 2, 1, c.pick(0x746b66, 0xc8c0b6, 0xded7cc));
        c.rect(108, 142, 104, 2, 0x15151b);
        for (int x : new int[] {118, 137, 156, 175, 194}) c.rect(x, 142, 10, 1, 0x3a4048);
        face(c, 100, 143, 120, 7, IRON);
        pin(c, 108, 146, IRON, 2);
        pin(c, 211, 146, IRON, 2);
    }

    private static int logX(int j) {
        return 114 + j % 2 * 33 + (j >> 1) * 3;
    }

    private static int logY(int j) {
        return 135 - 7 * (j >> 1);
    }

    private static int lumpX(int j) {
        return 120 + j * 8;
    }

    private static int lumpY(int j, int logs) {
        return 137 - j % 2 * 4 - (logs > 0 ? 8 : 0);
    }

    // ---- 风门

    /** 这一档的刻度在画面里多高。 */
    public static int notchY(int setting) {
        return 100 - 24 * setting;
    }

    /** 拖到这个高度是哪一档。 */
    public static int settingAt(double y) {
        return (int) Math.clamp(Math.round((notchY(0) - y) / 24), 0, WIDE_OPEN);
    }

    private static void damper(SceneCanvas c, View v) {
        if (v.damper == NO_DAMPER) {
            // Nothing fitted: the flue stands open in the brickwork, with no plate, no rod and no handle.
            c.seed(52);
            c.rect(289, 8, 42, 104, 0x2b1b1e);
            for (int row = 0; row < 8; row++) {
                int wide = row % 2 == 0 ? 20 : 12;
                brick(c, 290, 9 + row * 13, wide, 12, CHIMNEY[row % 3]);
                brick(c, 291 + wide, 9 + row * 13, 39 - wide, 12, CHIMNEY[(row + 1) % 3]);
            }
            c.rect(299, 21, 22, 78, 0x2b1b1e);
            c.rect(301, 23, 18, 74, 0x141217);
            c.rect(301, 23, 18, 2, 0x0c0b0e);
        } else {
            panel(c, 289, 8, 42, 104, IRON);
            c.rect(300, 18, 20, 90, 0x303136);
            c.rect(303, 20, 14, 86, 0x1c1a21);
            band(c, 308, 23, 5, 80, BRASS, true);
            for (int i = 0; i <= WIDE_OPEN; i++) {
                c.rect(294, notchY(i), 5, 1, 0xf2bc72);
                for (int j = 0; j <= i; j++) c.rect(321 + j * 2, notchY(i) - 1, 1, 3, 0xf2bc72);
            }
            int y = notchY(v.damper);
            face(c, 292, y - 7, 36, 15, BRASS, 3);
            c.rect(298, y - 2, 24, 4, 0x74362b);
            c.rect(298, y - 2, 24, 1, 0x341e1d);
        }
        c.oval(310, 131, 15, 15, IRON[0]);
        c.oval(310, 131, 14, 14, IRON[3]);
        c.oval(310, 131, 12, 12, 0x17171c);
        if (v.burning) c.glow(310, 131, 12, 0xff8a3a, .2 + .3 * v.air);
        if (v.damper == NO_DAMPER) return;
        double turn = new double[] {0, .5, .95, 1.5}[v.damper];
        for (int r = -11; r <= 11; r++) c.rect(310 + Math.round(Math.cos(turn) * r), 131 - Math.round(Math.sin(turn) * r), 2, 2, r < 0 ? BRASS[3] : BRASS[2]);
        pin(c, 310, 131, IRON, 1);
    }

    /** 指着风门时把手边上的两个小箭头：还能往哪边拖。 */
    public static void damperArrows(SceneCanvas c, int setting) {
        int y = notchY(setting);
        c.dotBox(291, y - 8, 38, 17, 0xffe6a1);
        if (setting < WIDE_OPEN) {
            c.line(306, y - 12, 310, y - 16, 0xffdc8a, 2);
            c.line(310, y - 16, 314, y - 12, 0xffdc8a, 2);
        }
        if (setting > 0) {
            c.line(306, y + 12, 310, y + 16, 0xffdc8a, 2);
            c.line(310, y + 16, 314, y + 12, 0xffdc8a, 2);
        }
    }

    private KilnScene() {}
}
