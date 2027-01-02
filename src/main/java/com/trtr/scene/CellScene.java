package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

import com.trtr.process.CellTrial.End;

/**
 * 电解槽的一幅画。左边一根柱子是这一排槽分掉的电压：蓝的真用来分解，红的全变成热，顶过那条线就通不过电。中间是剖开的槽：
 * 阳极变薄，阴极长厚，液越热越冒汽，越稀越淡。右边四道推子：电流、槽温、浓度、极板。捏住哪一道拖，别的三道跟着动：
 * 实心的是此刻，空心的是照这样下去会到哪里。只用 JDK，输入是一份 {@link View}。
 */
public final class CellScene {
    public enum Kind { COPPER, ZINC, WATER, DIAPHRAGM, MERCURY, SODIUM, MAGNESIUM, ALUMINIUM, PLATING }

    /** 一道推子：now 是此刻（或者手拖到的）在哪，later 是照这样下去会到哪，都是 0～1；marks 是要过的、不能过的线；held 是正被手捏着试。 */
    public record Slide(double now, double later, double[] marks, boolean held) {}

    /**
     * @param live     线上有电，也通得过
     * @param cells    一排几块；volts 是一整排两端要的电压，useful 是其中真用来分解的；wouldBe 是照这样下去最后要的电压
     * @param liquid   电解液（熔盐）的颜色；level 是装到几成，没有容器是 −1；kelvin 是它几度
     * @param molten   熔盐槽；frozen 是还没化开
     * @param anode    阳极还剩几成；cathode 是阴极上攒了几成
     * @param slime    底下的泥有几成
     * @param brisk    冒泡多急，0～1，就是电流占额定最大档的几成
     * @param work     电镀槽里挂的工件（贴图），没有是 null；coated 是镀上几成
     * @param ghost    拿着的东西放得进来
     * @param slides   电流、槽温、浓度、极板，依次
     * @param end      为什么停；runs 是还能转多久占一个钟头的几成
     */
    public record View(Kind kind, boolean live, int cells, double volts, double useful, double wouldBe, int liquid, double level, double kelvin, boolean molten, boolean frozen, double anode, double cathode,
            double slime, double brisk, boolean starved, int[] work, double coated, List<Slide> slides, End end, double runs) {}

    // ---- 哪里是什么

    public static final int BUS_X = 12, BUS_Y = 4, BUS_W = 48, BUS_H = 142;
    public static final int TANK_X = 66, TANK_Y = 4, TANK_W = 166, TANK_H = 142;
    public static final int DESK_X = 238, DESK_Y = 4, DESK_W = 94, DESK_H = 98;
    public static final int RESULT_X = 238, RESULT_Y = 105, RESULT_W = 94, RESULT_H = 41;
    private static final int TRACK_TOP = 24, TRACK_BOTTOM = 92, BUS_TOP = 14, BUS_BOTTOM = 136;
    /** 柱子画到多少伏。 */
    private static final double BUS_SCALE = 150, LINE_VOLTS = com.trtr.network.ElectricSettlement.BUS_VOLTS;

    public static int slideX(int slide) {
        return DESK_X + 8 + slide * 21;
    }

    public static double slideAt(double y) {
        return Math.clamp((TRACK_BOTTOM - y) / (TRACK_BOTTOM - TRACK_TOP), 0, 1);
    }

    private static double slideY(double share) {
        return TRACK_BOTTOM - Math.clamp(share, 0, 1) * (TRACK_BOTTOM - TRACK_TOP);
    }

    private static double voltY(double volts) {
        return BUS_BOTTOM - Math.clamp(volts / BUS_SCALE, 0, 1) * (BUS_BOTTOM - BUS_TOP);
    }

    // ---- 画

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        bus(c, t, v);
        if (v.molten) pot(c, t, v); else vat(c, t, v);
        desk(c, t, v);
        result(c, t, v);
    }

    /** 一排槽把母线的电压分掉多少。 */
    private static void bus(SceneCanvas c, double t, View v) {
        panel(c, BUS_X, BUS_Y, BUS_W, BUS_H, TIMBER);
        c.rect(BUS_X + 11, BUS_TOP - 3, 26, BUS_BOTTOM - BUS_TOP + 6, 0x15121a);
        int x = BUS_X + 13, w = 22;
        boolean over = v.volts > LINE_VOLTS + 1e-6;
        double line = voltY(LINE_VOLTS), top = voltY(v.volts);
        if (!over) for (int y = (int) line; y < top; y++) for (int i = 0; i < w; i++) if ((i + y) % 4 < 2) c.rect(x + i, y, 1, 1, 0x4a4046); // what no cell takes is burnt in the rheostat
        double split = voltY(Math.min(v.volts, v.useful)); // below: what really takes things apart; above: what only makes heat
        int red = over ? Math.floor(t * 3) % 2 == 0 ? 0xff5a48 : 0xa8342d : v.live ? 0xd8603c : 0x6e4a42, blue = v.live ? 0x4f8fc0 : 0x3f5568;
        c.rect(x, split, w, BUS_BOTTOM - split, blue);
        c.rect(x, split, 2, BUS_BOTTOM - split, mix(blue, 0xffffff, .35));
        c.rect(x, top, w, split - top, red);
        c.rect(x, top, 2, split - top, mix(red, 0xffffff, .35));
        int cells = Math.max(1, v.cells);
        double each = (BUS_BOTTOM - top) / cells;
        if (each >= 2) for (int i = 1; i < cells; i++) c.rect(x + w - 7, BUS_BOTTOM - each * i, 7, 1, 0x15121a); // one notch a cell
        double later = voltY(v.wouldBe);
        if (Math.abs(later - top) > 1) c.dots(x, later, x + w, later, 0xffe3a4);
        c.rect(BUS_X + 7, line, 34, 1, 0xffe9b0);
        c.rect(BUS_X + 7, line - 1, 3, 3, 0xffe9b0);
        c.rect(BUS_X + 38, line - 1, 3, 3, 0xffe9b0);
        bolt(c, BUS_X + 24, BUS_TOP + 2, over ? 0xff5a48 : v.live ? 0xffe27a : 0x6a5f58);
        if (over) {
            c.line(BUS_X + 17, BUS_TOP - 1, BUS_X + 31, BUS_TOP + 11, 0xff8a70, 1);
            c.line(BUS_X + 31, BUS_TOP - 1, BUS_X + 17, BUS_TOP + 11, 0xff8a70, 1);
        }
    }

    private static void bolt(SceneCanvas c, double x, double y, int rgb) {
        c.poly(rgb, x + 2, y - 1, x - 4, y + 6, x, y + 6, x - 2, y + 12, x + 5, y + 4, x + 1, y + 4);
    }

    // ---- 水溶液槽：极板从母排上挂进下面那缸液里

    private static final int[] CARBON = {0x131217, 0x2a292f, 0x45434b, 0x68656e, 0x96939b}, LEAD = {0x23262c, 0x454b54, 0x6b747e, 0x949faa, 0xc2ccd4};

    private static int[] metal(Kind kind) {
        return switch (kind) {
            case COPPER -> COPPER;
            case ALUMINIUM -> new int[] {0x3b4148, 0x7c868f, 0xb3bdc5, 0xdbe3e8, 0xffffff};
            case SODIUM, MAGNESIUM -> new int[] {0x3f4040, 0x88897f, 0xc0c0b2, 0xe2e2d6, 0xfdfdf2};
            default -> new int[] {0x2c3840, 0x5c6f7a, 0x8ba0aa, 0xb8cad0, 0xe6f2f2};
        };
    }

    private static void vat(SceneCanvas c, double t, View v) {
        int left = 78, right = 220, top = 44, floor = 138;
        c.oval(149, 142, 84, 5, 0x2a1b1a);
        if (v.level < 0) {
            c.dotBox(left - 4, top, right - left + 8, floor - top, HINT);
        } else {
            face(c, left - 7, top - 3, right - left + 14, floor - top + 8, RAW, 3);
            c.rect(left - 1, top - 2, right - left + 2, floor - top + 3, 0x1b171c);
            double surface = floor - (floor - top - 4) * Math.clamp(v.level, 0, 1);
            int body = mix(0x1b2329, v.liquid, .8);
            c.rect(left, surface, right - left, floor - surface, body);
            c.rect(left, surface, right - left, 1, mix(v.liquid, 0xffffff, .55));
            double hot = Math.clamp((v.kelvin - 293) / 80, 0, 1);
            c.faded(.28 * hot, () -> c.rect(left, surface, right - left, floor - surface, 0xff6a2c));
            for (int i = 0; i < 9 * hot; i++) { // it shimmers, then it steams
                double z = (t * (8 + 10 * hot) + i * 7) % 26, x = left + 12 + i * 15 + 3 * Math.sin(t * 2 + i);
                c.faded((1 - z / 26) * .9 * hot, () -> c.oval(x, surface - 3 - z, 2 + z * .16, 2 + z * .12, 0xe8eeee));
            }
        }
        // the two bars the plates hang from: cathode bar in front, anode bar behind
        boolean busy = v.live && v.brisk > 0;
        band(c, 72, 27, 154, 5, v.kind == Kind.PLATING || v.kind == Kind.COPPER ? COPPER : BRASS, false);
        band(c, 72, 35, 154, 4, STEEL, false);
        double surface = v.level < 0 ? 200 : floor - (floor - top - 4) * Math.clamp(v.level, 0, 1);
        int pairs = v.kind == Kind.PLATING ? 1 : 3;
        for (int i = 0; i <= pairs; i++) { // anodes
            double x = v.kind == Kind.PLATING ? 92 + i * 104 : 88 + i * 40;
            boolean eaten = v.kind == Kind.COPPER;
            double thick = eaten ? 2 + 9 * Math.clamp(v.anode, 0, 1) : 5;
            if (eaten && v.anode <= 0) {
                c.dotBox(x - 4, 44, 9, 70, HINT);
                continue;
            }
            c.rect(x, 30, 2, 12, 0x2a1b1a);
            band(c, x + 1 - thick / 2, 42, thick, 76, eaten ? new int[] {0x3a2420, 0x6e4030, 0x95583d, 0xb77a55, 0xd8a67e} : CARBON, true);
            if (busy && (v.kind != Kind.COPPER)) bubbles(c, t, x + 1, surface, 116, v.brisk, v.kind == Kind.DIAPHRAGM || v.kind == Kind.MERCURY ? 0xd9ea78 : 0xe4f2f6, i);
        }
        if (v.kind == Kind.PLATING) {
            work(c, t, v, surface);
        } else if (v.kind == Kind.MERCURY) { // the cathode is a sheet of quicksilver on the floor
            double deep = 3 + 6 * Math.clamp(v.cathode, 0, 1);
            if (v.cathode > 0) {
                c.rect(left, floor - deep, right - left, deep, 0x8d99a3);
                c.rect(left, floor - deep, right - left, 1, 0xf2fbff);
                for (int i = 0; i < 6; i++) c.rect(left + (t * 6 + i * 27) % (right - left - 12), floor - deep + 2, 9, 1, 0xc9d5dc);
            } else {
                c.dotBox(left + 2, floor - 7, right - left - 5, 6, HINT);
            }
        } else {
            for (int i = 0; i < pairs; i++) { // cathodes, grown thick with what comes down on them
                double x = 108 + i * 40, grown = 2 + 9 * Math.clamp(v.cathode, 0, 1);
                c.rect(x, 37, 2, 6, 0x2a1b1a);
                int[] p = v.kind == Kind.COPPER || v.kind == Kind.ZINC ? metal(v.kind) : LEAD;
                band(c, x + 1 - grown / 2, 43, grown, 73, p, true);
                if (v.cathode > .05 && v.kind != Kind.WATER && v.kind != Kind.DIAPHRAGM) {
                    c.seed(31 + i);
                    for (int k = 0; k < 16; k++) c.rect(x + 1 - grown / 2 - c.random(0, 1), 46 + k * 4.3, grown + c.random(1, 2), 2, p[c.random(2, 4)]);
                }
                if (busy && v.kind != Kind.COPPER) bubbles(c, t + 3, x + 1, surface, 114, v.brisk * (v.kind == Kind.ZINC ? .25 : 1), 0xffffff, i + 7);
                if (v.kind == Kind.DIAPHRAGM) for (int y = 48; y < 130; y += 3) c.rect(x - 9 + (i % 2) * 0, y, 1, 2, 0xe0d6bb);
            }
        }
        if (v.slime > 0) { // gold and silver go down as mud
            c.seed(8);
            for (int i = 0; i < 60; i++) c.rect(c.random(left, right - 5), floor - 1 - c.random(0, (int) Math.ceil(6 * v.slime)), c.random(2, 5), 1, c.pick(0x241f22, 0x3a3230, 0x5a4b3a));
        }
        gas(c, t, v, busy);
    }

    private static void bubbles(SceneCanvas c, double t, double x, double surface, double from, double brisk, int rgb, int seed) {
        int n = (int) Math.round(3 + 15 * Math.sqrt(brisk));
        for (int i = 0; i < n; i++) {
            double z = (t * (.35 + .5 * brisk) + i * .618 + seed * .29) % 1, y = from - z * (from - surface), side = (i % 2 == 0 ? -1 : 1) * (4 + z * 3 + Math.sin(t * 6 + i));
            if (y > surface) c.rect(x + side, y, i % 3 == 0 ? 2 : 1, i % 3 == 0 ? 2 : 1, rgb);
        }
    }

    /** 气从两头出去：左边阴极的氢，右边阳极的氧、氯、二氧化碳。 */
    private static void gas(SceneCanvas c, double t, View v, boolean busy) {
        boolean left = v.kind == Kind.WATER || v.kind == Kind.DIAPHRAGM || v.kind == Kind.MERCURY, right = v.kind != Kind.COPPER;
        int yellow = v.kind == Kind.DIAPHRAGM || v.kind == Kind.MERCURY || v.kind == Kind.SODIUM || v.kind == Kind.MAGNESIUM ? 0xcfe06a : v.kind == Kind.ALUMINIUM ? 0xb9b2ac : 0xbfe4f4;
        int rim = v.molten ? 52 : 42;
        if (left) {
            band(c, 80, 12, 7, rim - 12, IRON, true);
            band(c, 64, 12, 20, 7, IRON, false);
            if (busy) for (int i = 0; i < 6; i++) {
                double z = (t * 16 + i * 8) % 46;
                c.rect(z < rim - 16 ? 82 : 82 - (z - rim + 16), z < rim - 16 ? rim - 4 - z : 14, 2, 2, 0xf6fbff);
            }
        }
        if (right) {
            band(c, 211, 12, 7, rim - 12, IRON, true);
            band(c, 214, 12, 20, 7, IRON, false);
            if (busy) for (int i = 0; i < 6; i++) {
                double z = (t * 16 + i * 8) % 46;
                c.rect(z < rim - 16 ? 213 : 213 + (z - rim + 16), z < rim - 16 ? rim - 4 - z : 14, 2, 2, yellow);
            }
        }
    }

    /** 电镀：工件挂在两片阳极中间，从下往上镀上一层。 */
    private static void work(SceneCanvas c, double t, View v, double surface) {
        c.rect(148, 36, 2, 30, 0x2a1b1a);
        if (v.work == null) {
            c.dotBox(132, 66, 34, 34, HINT);
            return;
        }
        int side = (int) Math.sqrt(v.work.length), dot = Math.max(1, 32 / side);
        double line = 98 - 32 * v.coated;
        for (int row = 0; row < side; row++) for (int column = 0; column < side; column++) {
            int argb = v.work[row * side + column];
            if ((argb >>> 24) < 128) continue;
            int y = 66 + row * dot, rgb = argb & 0xFFFFFF;
            c.rect(133 + column * dot, y, dot, dot, y >= line && v.coated > 0 ? mix(rgb, v.liquid, .55) : rgb);
        }
        if (v.live && v.brisk > 0) for (int i = 0; i < 12; i++) { // metal on its way across
            double z = (t * .5 + i * .083) % 1, x = 96 + z * 38;
            c.rect(x, 70 + i * 9 % 30, 1, 1, mix(v.liquid, 0xffffff, .5));
            c.rect(298 - x, 73 + i * 7 % 30, 1, 1, mix(v.liquid, 0xffffff, .5));
        }
    }

    // ---- 熔盐槽：钢壳衬着碳，碳块从上头插进去，金属落在底下（铝）或者浮上来（钠、镁）

    private static void pot(SceneCanvas c, double t, View v) {
        c.oval(149, 142, 84, 5, 0x2a1b1a);
        face(c, 70, 52, 158, 92, IRON, 3);
        c.rect(78, 52, 142, 84, 0x1b171c);
        c.poly(0x29272d, 78, 52, 88, 52, 94, 128, 204, 128, 210, 52, 220, 52, 220, 136, 78, 136);
        int left = 92, right = 206, floor = 128;
        double top = floor - 56 * Math.clamp(v.level, 0, 1);
        int glow = v.frozen ? 0x8f8a84 : mix(fire(Math.max(1000, v.kelvin)), 0xffffff, .12);
        if (v.level > 0) {
            c.rect(left, top, right - left, floor - top, v.frozen ? 0x77726e : glow);
            if (v.frozen) {
                c.seed(3);
                for (int i = 0; i < 40; i++) c.rect(c.random(left, right - 5), c.random((int) top, floor - 2), c.random(2, 6), 1, c.pick(0x9b958e, 0x5f5b58, 0xb9b3ab));
                double warm = Math.clamp((v.kelvin - 500) / 500, 0, 1);
                if (warm > 0) c.glow(149, 112, 50, fire(Math.max(800, v.kelvin)), .5 * warm);
            } else {
                for (int i = 0; i < 8; i++) c.rect(left + (t * 7 + i * 29) % (right - left - 10), top + 6 + i * 6 % Math.max(4, floor - top - 8), 9, 1, mix(glow, 0xffffff, .4));
                c.glow(149, top, 66, fire(Math.max(1000, v.kelvin)), .5);
                // a crust on top keeps the heat in
                c.rect(left, top - 3, right - left, 3, 0x8c857d);
                for (int x = left; x < right; x += 7) c.rect(x, top - 4, 4, 1, 0xb7b0a6);
            }
        } else {
            c.dotBox(left + 2, 76, right - left - 5, 50, HINT);
        }
        boolean floats = v.kind != Kind.ALUMINIUM;
        int[] m = metal(v.kind);
        double deep = 1 + 15 * Math.clamp(v.cathode, 0, 1);
        if (v.cathode > .002) {
            double y = floats ? top - 1 : floor - deep;
            int x0 = floats ? 150 : left, x1 = right;
            c.rect(x0, y, x1 - x0, deep, m[2]);
            c.rect(x0, y, x1 - x0, Math.max(1, deep * .3), m[4]);
        }
        boolean busy = v.live && v.brisk > 0;
        band(c, 72, 18, 154, 6, COPPER, false);
        for (int i = 0; i < 3; i++) { // carbon, eaten away from below in the aluminium pot and only there
            double x = 102 + i * 36, high = v.kind == Kind.ALUMINIUM ? 16 + 44 * Math.clamp(v.anode, 0, 1) : 50, bottom = Math.min(floor - 14, Math.max(top + 14, 100));
            if (v.kind == Kind.ALUMINIUM && v.anode <= 0) {
                c.dotBox(x, 50, 22, 50, HINT);
                continue;
            }
            c.rect(x + 9, 22, 4, bottom - high - 20, 0x35414a);
            face(c, x, bottom - high, 22, high, CARBON, 3);
            if ((busy || v.starved) && !v.frozen) {
                if (v.starved) { // a film of gas under the block, and the arc strikes through it
                    for (int k = 0; k < 5; k++) c.line(x + 2 + k * 5, bottom, x + 4 + k * 5 + 2 * Math.sin(t * 40 + k * 3 + i), bottom + 5 + 2 * Math.sin(t * 53 + k), k % 2 == 0 ? 0xffffff : 0xbfd0ff);
                    c.glow(x + 11, bottom + 3, 24, 0xdfe8ff, .6 + .3 * Math.sin(t * 29 + i));
                } else {
                    bubbles(c, t, x + 11, top, bottom, v.brisk * .6, 0xfff6dc, i);
                }
            }
        }
        gas(c, t, v, busy && !v.starved && !v.frozen);
    }

    // ---- 四道推子

    private static void desk(SceneCanvas c, double t, View v) {
        panel(c, DESK_X, DESK_Y, DESK_W, DESK_H, TIMBER);
        for (int i = 0; i < v.slides.size(); i++) {
            Slide slide = v.slides.get(i);
            int x = slideX(i);
            c.rect(x + 2, TRACK_TOP - 3, 12, TRACK_BOTTOM - TRACK_TOP + 7, 0x15121a);
            for (int y = TRACK_TOP; y <= TRACK_BOTTOM; y++) {
                double share = slideAt(y);
                c.rect(x + 5, y, 6, 1, switch (i) {
                    case 0 -> mix(0x2b3038, 0xffe27a, share);
                    case 1 -> v.molten ? fire(500 + 900 * share) : mix(0x3f7fb0, 0xff6a3c, share);
                    case 2 -> mix(0x38414a, v.liquid, .15 + .85 * share);
                    default -> mix(0x2a292f, v.kind == Kind.COPPER ? 0xc06135 : v.kind == Kind.MERCURY ? 0xc9d5dc : 0x9c98a2, .2 + .8 * share);
                });
            }
            if (i == 0) for (int k = 0; k < 5; k++) c.rect(x + 2, slideY(k / 4.0), 12, 1, 0x8a7a5a); // five taps on the rheostat
            for (double mark : slide.marks) {
                c.rect(x + 1, slideY(mark), 14, 1, 0xe9fbff);
                c.rect(x, slideY(mark) - 1, 2, 3, 0xe9fbff);
            }
            double now = slideY(slide.now), later = slideY(slide.later);
            if (Math.abs(later - now) > 1.5) { // where it is going
                for (double y = Math.min(now, later) + 2; y < Math.max(now, later) - 1; y += 3) c.rect(x + 7, y, 2, 1, 0xffe3a4);
                c.dotBox(x + 3, later - 3, 10, 6, 0xffe3a4);
            }
            face(c, x, now - 4, 16, 8, i == 0 ? BRASS : slide.held ? COPPER : STEEL, 2);
            c.rect(x + 3, now, 10, 1, 0x15121a);
            if (slide.held) c.dotBox(x - 2, now - 6, 19, 11, 0xffffff);
            icon(c, i, x + 8, 15, v);
        }
    }

    private static void icon(SceneCanvas c, int which, double x, double y, View v) {
        switch (which) {
            case 0 -> bolt(c, x, y - 7, 0xffe27a);
            case 1 -> {
                c.rect(x - 1, y - 7, 3, 9, 0xe6efe8);
                c.oval(x, y + 3, 3, 3, 0xe6efe8);
                c.oval(x, y + 3, 2, 2, 0xe2442e);
                c.rect(x, y - 4, 1, 7, 0xe2442e);
            }
            case 2 -> {
                c.oval(x, y + 2, 4, 4, mix(v.liquid, 0xffffff, .25));
                c.poly(mix(v.liquid, 0xffffff, .25), x - 3, y + 1, x, y - 7, x + 4, y + 1);
                c.rect(x - 2, y, 1, 3, 0xffffff);
            }
            default -> {
                for (int k = 0; k < 3; k++) c.rect(x - 5 + k * 4, y - 6, 3, 12, k == 1 ? 0xb8cad0 : 0x77737c);
                c.rect(x - 6, y - 7, 13, 1, 0xaa6731);
            }
        }
    }

    // ---- 照这样下去

    private static void result(SceneCanvas c, double t, View v) {
        panel(c, RESULT_X, RESULT_Y, RESULT_W, RESULT_H, TIMBER);
        c.rect(RESULT_X + 5, RESULT_Y + 5, RESULT_W - 10, RESULT_H - 10, 0x2f211f);
        int x = RESULT_X + 18, y = RESULT_Y + 15;
        switch (v.kind) {
            case WATER, DIAPHRAGM, MERCURY -> {
                c.oval(x, y, 8, 7, 0x5b7488);
                c.oval(x, y, 7, 6, 0xdcebf2);
                c.oval(x - 2, y - 2, 2, 2, 0xffffff);
                if (v.kind != Kind.WATER) {
                    c.oval(x + 9, y + 3, 5, 4, 0x6b6f2c);
                    c.oval(x + 9, y + 3, 4, 3, 0xd9ea78);
                }
            }
            default -> SceneArt.bar(c, x - 10, y - 6, 24, 9, metal(v.kind == Kind.PLATING ? Kind.ZINC : v.kind));
        }
        // how long it goes on like this: the whole bar is an hour
        int bx = RESULT_X + 9, by = RESULT_Y + 28, w = RESULT_W - 30;
        c.rect(bx - 1, by - 1, w + 2, 8, 0x15111a);
        c.rect(bx, by, w, 6, 0x453430);
        boolean bad = v.end != End.GOES_ON && v.end != End.COATED;
        c.rect(bx, by, w * Math.clamp(v.runs, 0, 1), 6, v.end == End.GOES_ON ? 0x8fd08a : v.end == End.COATED ? 0xffe27a : v.runs <= .02 ? 0xff5a48 : 0xf0a04a);
        for (int i = 1; i < 6; i++) c.rect(bx + w * i / 6.0, by + 4, 1, 2, 0x15111a);
        reason(c, t, v.end, bx + w + 8, by + 2, bad && v.runs < .05 && Math.floor(t * 3) % 2 == 0);
    }

    /** 停在什么上头。 */
    private static void reason(SceneCanvas c, double t, End end, int x, int y, boolean blink) {
        int rgb = blink ? 0xff8a70 : 0xffe3a4;
        switch (end) {
            case GOES_ON -> {
                c.line(x - 4, y, x + 3, y, 0x8fd08a, 2);
                c.line(x + 1, y - 3, x + 4, y, 0x8fd08a, 1);
                c.line(x + 1, y + 4, x + 4, y + 1, 0x8fd08a, 1);
            }
            case SPENT, NOT_READY -> { // an empty drop
                c.oval(x, y + 1, 4, 4, rgb);
                c.poly(rgb, x - 3, y, x, y - 7, x + 4, y);
                c.oval(x, y + 1, 2, 2, 0x2f211f);
            }
            case NO_ANODE -> {
                c.dotBox(x - 3, y - 6, 6, 11, rgb);
                c.rect(x - 4, y - 7, 9, 1, rgb);
            }
            case COATED -> {
                c.line(x - 4, y, x - 1, y + 4, 0x8fd08a, 2);
                c.line(x - 1, y + 4, x + 4, y - 4, 0x8fd08a, 2);
            }
            case TOO_MANY_VOLTS -> {
                bolt(c, x, y - 6, rgb);
                c.line(x - 5, y - 5, x + 5, y + 5, 0xff5a48, 1);
            }
            case STARVED -> {
                for (int i = 0; i < 8; i++) c.line(x + Math.cos(i * .785) * 2, y + Math.sin(i * .785) * 2, x + Math.cos(i * .785) * 5, y + Math.sin(i * .785) * 5, rgb);
            }
            case COLD -> {
                for (int i = 0; i < 3; i++) c.line(x - Math.cos(i * 1.047) * 5, y - Math.sin(i * 1.047) * 5, x + Math.cos(i * 1.047) * 5, y + Math.sin(i * 1.047) * 5, 0xcfe8ff);
            }
            case POISONED -> {
                c.oval(x, y, 5, 5, 0x6a8f3c);
                c.rect(x - 1, y - 3, 2, 4, 0x15111a);
                c.rect(x - 1, y + 2, 2, 1, 0x15111a);
            }
        }
    }

    private CellScene() {}
}
