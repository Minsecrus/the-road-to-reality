package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

import com.trtr.scene.CrucibleScene.Blower;

/**
 * 石灰竖窑界面那幅画：剖开的窑膛，左半是架子上的坯和砖，右半是从窑口码下来的料柱，一件石头从外往里变白；底下火膛，右边出来的石灰。
 * 窑口敞着多少，热就跑掉多少。右上角并排两摞炭：一块石头，烧一柱就停要这么多，一直添着要这么多，高矮一比就看得出。
 * 只用 JDK，输入是一份 {@link View}。
 */
public final class LimeScene {
    public static final int SCALE_X = 266, SCALE_TOP = 10, SCALE_BOTTOM = 102;
    /** 窑膛的左右壁、架子和料柱的分界、底。 */
    public static final int LEFT = 76, MIDDLE = 174, RIGHT = 238, FLOOR = 110;
    private static final int TALLEST = 86, PER_CELL = 4;
    public static final int BOARD_X = 290, BOARD_Y = 5, BOARD_W = 42, BOARD_H = 99;
    public static final int LIME_X = 258, LIME_Y = 110, LIME_W = 74, LIME_H = 38;
    public static final int BELLOWS_X = 12, BELLOWS_Y = 102;
    private static final int[] STONE = {0x3f3a38, 0x7b736b, 0xa59b8e, 0xcfc5b4}, MARL = {0x40362e, 0x7d6c58, 0xa69376, 0xcdbb98}, WHITE = {0x8d877f, 0xcdc7bd, 0xefeae1, 0xffffff};
    private static final int[][] WALL = {{0x512928, 0x925039, 0xbf7451, 0xa85b3a}, {0x5e302a, 0x874031, 0xbf6443, 0x9e4b35}, {0x6c322a, 0xa94c32, 0xcd6c3e, 0xa45c37}};

    public enum Kind { STONE, MARL, COAL, LIME }

    /** 料柱里的一件；baked 是烧透了几成。 */
    public record Piece(Kind kind, double baked) {}

    /** 架子上的一格：picture 是物品的贴图（0xAARRGGBB，边长 16 或 32），baked 是保温走了几成。 */
    public record Ware(int[] picture, double baked) {}

    /**
     * @param tierK     窑膛各层的温度，从火膛往上；有几层就是窑膛几格高
     * @param mouth     敞着窑口，码得进料柱；不敞的窑整个窑膛都是架子
     * @param ghosts    拿着、指着的料会接着码在料柱顶上的几件
     * @param topUp     窑热着、料柱矮下去了：虚线描出还能添的那些
     * @param shelf     架子的每一格，空的是 null；ghost 是拿着的坯会落在 ghostSlot 的样子
     * @param missing   还缺几块炭才烧得透料柱
     * @param lime      窑底积了几件石灰
     * @param reach     这座窑烧得到的火色，K
     * @param once      一块石头几块炭：凉窑烧一柱就停；going 是一直添着。小于 0 是烧不成
     * @param kept      现在是不是正接着烧
     * @param bellows   接着的风箱，没有是 null；sunk 是皮囊瘪了几成
     */
    public record View(double[] tierK, boolean lit, boolean mouth, List<Piece> column, List<Kind> ghosts, boolean topUp, List<Ware> shelf, int[] ghost, int ghostSlot, int firewood, int charcoal,
            int missing, double ash, int lime, double[] needs, double reach, double once, double going, boolean kept, Blower bellows, double sunk) {
        public double kelvin() {
            return tierK[0];
        }

        int capacity() {
            return tierK.length * PER_CELL;
        }
    }

    // ---- 哪一格在哪里

    private static int tall(int tiers) {
        return Math.min(TALLEST, tiers * 30);
    }

    public static int mouthY(int tiers) {
        return FLOOR - tall(tiers);
    }

    /** 料柱里第 index 件的左、上、宽、高。 */
    public static double[] place(int index, int tiers) {
        double tier = (double) tall(tiers) / tiers;
        int in = index % PER_CELL;
        double floor = FLOOR - tier * (index / PER_CELL);
        boolean slabs = tier >= 20; // two broad slabs on two in a low kiln, four lumps in a row in a tall one
        return slabs ? new double[] {MIDDLE + in % 2 * 32, floor - tier / 2 * (1 + in / 2), 32, tier / 2} : new double[] {MIDDLE + in * 16, floor - tier, 16, tier};
    }

    private static int shelfRight(boolean mouth) {
        return mouth ? MIDDLE - 2 : RIGHT;
    }

    private static int columns(int slots, int tiers, boolean mouth) {
        int rows = Math.max(1, tall(tiers) / 17), most = (shelfRight(mouth) - LEFT) / 16;
        for (int columns = 3; columns < most; columns++) if ((slots + columns - 1) / columns <= rows) return columns;
        return most;
    }

    /** 架子第 slot 格的左、上、宽、高，从下往上排。 */
    public static int[] slot(int slot, int slots, int tiers, boolean mouth) {
        int columns = columns(slots, tiers, mouth), rows = (slots + columns - 1) / columns, width = Math.min(32, (shelfRight(mouth) - LEFT) / columns), high = Math.min(29, tall(tiers) / rows);
        return new int[] {LEFT + 1 + slot % columns * width, FLOOR - high * (slot / columns + 1), width, high};
    }

    // ---- 画

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        double heat = Math.clamp((v.kelvin() - 760) / 480, 0, 1);
        walls(c, v);
        chamber(c, v, heat);
        shelves(c, v);
        if (v.mouth) column(c, t, v);
        hearth(c, t, v, heat);
        escaping(c, t, v);
        if (v.bellows != null) bellows(c, t, v);
        fireScale(c, t, SCALE_X, SCALE_TOP, SCALE_BOTTOM, v.kelvin(), v.reach, v.needs);
        if (v.mouth) {
            board(c, t, v);
            lime(c, v);
        }
    }

    private static void walls(SceneCanvas c, View v) {
        int top = mouthY(v.tierK.length) - 3;
        c.seed(136);
        c.rect(58, top, 198, 150 - top, 0x3b2422);
        int row = 0;
        for (int y = 150; y > top; y -= 10, row++) {
            int from = Math.max(top, y - 10);
            if (y - from < 4) continue;
            for (int x = 60 - row % 2 * 14; x < 254; x += 28) {
                int left = Math.max(60, x), right = Math.min(254, x + 27);
                if (right - left > 3) brick(c, left, from, right - left, y - from, c.pick(WALL));
            }
        }
        for (int x : new int[] {58, 236}) face(c, x, top - 3, 20, 4, IRON, 1);
        if (!v.mouth) {
            for (int x = 60; x < 254; x += 28) brick(c, x, top - 4, 27, 8, WALL[x / 28 % 3]);
        }
    }

    private static void chamber(SceneCanvas c, View v, double heat) {
        int tiers = v.tierK.length, top = mouthY(tiers);
        double tier = (double) tall(tiers) / tiers;
        c.rect(LEFT - 1, top, RIGHT - LEFT + 2, FLOOR - top + 1, 0x17131a);
        c.push();
        c.clip(LEFT, top, RIGHT - LEFT, FLOOR - top);
        c.seed(91);
        for (int y = top; y < FLOOR; y += 9) for (int x = LEFT + (y / 9 % 2) * 9; x < RIGHT - 8; x += 19) brick(c, x, y, 18, Math.min(8, FLOOR - y), new int[] {0x1c161b, 0x2c1e22, 0x3a2527, 0x322125});
        c.pop();
        for (int i = 0; i < tiers; i++) { // each storey in its own heat: the smoke gives it up on the way
            double warm = Math.clamp((v.tierK[i] - 760) / 560, 0, 1);
            double floor = FLOOR - tier * i;
            int colour = fire(Math.min(v.tierK[i], 1330));
            if (warm > 0) c.faded(.16 + .3 * warm, () -> c.rect(LEFT, floor - tier, RIGHT - LEFT, Math.round(floor) - Math.round(floor - tier), colour));
        }
        if (heat > 0) c.glow(157, FLOOR + 8, 92, fire(Math.min(v.kelvin(), 1330)), .5 * heat);
    }

    private static void shelves(SceneCanvas c, View v) {
        int tiers = v.tierK.length, slots = v.shelf.size();
        for (int i = 0; i < slots; i++) {
            int[] at = slot(i, slots, tiers, v.mouth);
            double k = v.tierK[Math.min(tiers - 1, i * tiers / slots)];
            int[] plate = hot(new int[] {0x3d2221, 0x633024, 0x9f5532, 0xd57e43, 0xffb965}, k - 120);
            c.rect(at[0], at[1] + at[3] - 2, at[2], 2, plate[1]);
            c.rect(at[0], at[1] + at[3] - 2, at[2], 1, plate[3]);
            int x = at[0] + (at[2] - 16) / 2, y = at[1] + at[3] - 18;
            Ware ware = v.shelf.get(i);
            if (ware != null) {
                icon(c, ware.picture, x, y, k);
                if (ware.baked > 0) {
                    c.rect(x, at[1] + at[3] - 2, 16, 2, 0x2a1a18);
                    c.rect(x, at[1] + at[3] - 2, 16 * ware.baked, 2, 0xffd27a);
                }
            } else if (v.ghost != null && v.ghostSlot == i) {
                c.faded(.5, () -> icon(c, v.ghost, x, y, 293));
                c.dotBox(x - 1, y - 1, 17, 17, HINT);
            }
        }
    }

    /** 物品自己的图标，占 16×16，热了照样盖上红光。 */
    private static void icon(SceneCanvas c, int[] pixels, int x, int y, double kelvin) {
        int side = (int) Math.sqrt(pixels.length), step = Math.max(1, side / 16);
        double share = Math.clamp((kelvin - 760) / 480, 0, .6);
        for (int row = 0; row < 16; row++) {
            for (int column = 0; column < 16; column++) {
                int argb = pixels[row * step * side + column * step];
                if ((argb >>> 24) < 128) continue;
                int rgb = argb & 0xFFFFFF, light = ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10;
                c.rect(x + column, y + row, 1, 1, share > 0 ? mix(rgb, fire(kelvin + (light - 128) * 2), share) : rgb);
            }
        }
    }

    // ---- 料柱

    private static void column(SceneCanvas c, double t, View v) {
        int tiers = v.tierK.length, size = v.column.size();
        c.push();
        c.clip(MIDDLE - 1, 0, RIGHT - MIDDLE + 2, 150);
        for (int i = 0; i < size; i++) {
            Piece piece = v.column.get(i);
            lump(c, place(i, tiers), piece.kind, piece.baked, v.tierK[Math.min(tiers - 1, i / PER_CELL)], i);
        }
        int offered = Math.min(v.ghosts.size(), v.capacity() - size);
        for (int i = 0; i < offered; i++) {
            int at = size + i;
            double[] box = place(at, tiers);
            c.faded(.5 + .12 * Math.sin(t * 3), () -> lump(c, box, v.ghosts.get(at - size), 0, 293, at));
            c.dotBox(box[0] + 1, box[1] + 1, box[2] - 3, box[3] - 2, HINT);
        }
        if (v.topUp && offered == 0) {
            for (int i = size; i < v.capacity(); i++) {
                double[] box = place(i, tiers);
                boolean stone = (i - size) % 3 == 0;
                c.faded(.2, () -> lump(c, box, stone ? Kind.STONE : Kind.COAL, 0, 293, 0));
                c.dotBox(box[0] + 1, box[1] + 1, box[2] - 3, box[3] - 2, stone ? 0xd9cfbe : 0x8d8189);
            }
        }
        c.pop();
    }

    /** 一件料，占满给它的那一格。石头从外往里变白，中间灰的是还没烧到的心。 */
    private static void lump(SceneCanvas c, double[] box, Kind kind, double baked, double kelvin, int seed) {
        double k = kelvin - 90;
        if (kind == Kind.COAL) {
            lump(c, box, hot(COAL, k, .8), seed);
            return;
        }
        int[] raw = hot(kind == Kind.MARL ? MARL : STONE, k, .5), white = hot(WHITE, k, .42);
        if (kind == Kind.LIME || baked >= 1) {
            lump(c, box, white, seed);
        } else if (baked <= 0) {
            lump(c, box, raw, seed);
        } else {
            lump(c, box, white, seed);
            double core = Math.sqrt(1 - baked), w = box[2] * core - 2, h = Math.max(1, box[3] * core - 2);
            if (w > 2) c.oval(box[0] + box[2] / 2, box[1] + box[3] / 2, w / 2, h / 2, raw[1]);
            if (w > 5) c.oval(box[0] + box[2] / 2 - 1, box[1] + box[3] / 2 - .5, w / 2 - 1.5, Math.max(.5, h / 2 - 1.5), raw[2]);
        }
    }

    private static void lump(SceneCanvas c, double[] box, int[] p, int seed) {
        double x = box[0], y = box[1], w = box[2] - 1, h = box[3] - 1;
        double lean = seed * 7 % 5 * .03, cut = Math.min(4, h * .4);
        c.poly(p[0], x + 1, y + h, x, y + h * .55, x + cut + w * lean, y, x + w - cut * 1.3, y + h * lean, x + w, y + h * .4, x + w - 1, y + h);
        if (h < 4) {
            c.rect(x + 2, y, w - 4, Math.max(1, h - 1), p[2]);
            return;
        }
        c.poly(p[1], x + 2, y + h - 1, x + 1, y + h * .55, x + cut + w * lean + 1, y + 1, x + w - cut * 1.3, y + h * lean + 1, x + w - 1, y + h * .42, x + w - 2, y + h - 1);
        c.poly(p[2], x + 1, y + h * .55, x + cut + w * lean + 1, y + 1, x + w - cut * 1.3, y + h * lean + 1, x + w * .62, y + h * .62, x + 3, y + h * .72);
        c.line(x + cut + w * lean + 1, y + 1, x + w * .6, y + 1 + h * lean * .6, p[3]);
    }

    // ---- 火膛、窑口、风箱

    private static void hearth(SceneCanvas c, double t, View v, double heat) {
        c.push();
        c.translate(-3, 30);
        c.scale(1, .8);
        KilnScene.hearth(c, new KilnScene.View(v.kelvin(), v.lit, v.firewood == 0, v.firewood, v.charcoal, v.ash, 0, 1, KilnScene.NO_DAMPER, List.of(), null, -1, -1, v.missing, false, v.needs, v.reach, false), t, heat);
        c.pop();
    }

    /** 从窑口跑掉的热：料柱盖住几成，就少照出去几成。 */
    private static void escaping(SceneCanvas c, double t, View v) {
        int mouth = mouthY(v.tierK.length);
        double top = v.tierK[v.tierK.length - 1], warm = Math.clamp((v.kelvin() - 700) / 500, 0, 1);
        if (v.lit) smoke(c, t, v.mouth ? 205 : 156, mouth - 4, v.kelvin() < 800, 5);
        if (!v.mouth || warm <= 0) return;
        double open = 1 - (double) v.column.size() / v.capacity();
        c.glow(157, mouth - 2, 30 + 46 * open, fire(Math.min(1330, Math.max(top, 900))), warm * (.14 + .7 * open));
        int rays = (int) Math.round(9 * open);
        for (int i = 0; i < rays; i++) { // heat shining out past an empty shaft
            double x = LEFT + 9 + i * 17.5, high = (8 + 13 * open) * warm;
            for (int k = 0; k < high; k++) {
                double sway = 2 * Math.sin(k * .55 - t * 5 + i);
                int y = mouth - 3 - k;
                c.faded((1 - k / high) * .9, () -> c.rect(x + sway, y, 2, 1, 0xffb04a));
            }
        }
    }

    private static void bellows(SceneCanvas c, double t, View v) {
        int w = BloomeryScene.SPARE_W, h = BloomeryScene.SPARE_H;
        face(c, BELLOWS_X - 2, BELLOWS_Y - 2, w + 4, h + 4, TIMBER);
        c.rect(BELLOWS_X, BELLOWS_Y, w, h, 0x573628);
        c.push();
        c.clip(BELLOWS_X, BELLOWS_Y, w, h);
        c.translate(BELLOWS_X - 2, BELLOWS_Y - 13);
        c.scale(.38, .38);
        CrucibleScene.bellows(c, t, v.bellows, v.sunk, false);
        c.pop();
    }

    // ---- 一块石头烧几块炭

    private static final int LUMP = 10, MOST = 7;
    private static final int[] PALE_COAL = {0x17151b, 0x3a3740, 0x6a6069, 0xa79ca2};

    /** 哪一摞的左边：0 是烧一柱就停，1 是一直添着。 */
    public static int pileX(int which) {
        return BOARD_X + 4 + which * 18;
    }

    private static void board(SceneCanvas c, double t, View v) {
        face(c, BOARD_X, BOARD_Y, BOARD_W, BOARD_H, TIMBER, 2);
        c.rect(BOARD_X + 3, BOARD_Y + 3, BOARD_W - 6, BOARD_H - 6, 0x33221e);
        int now = pileX(v.kept ? 1 : 0);
        c.rect(now, BOARD_Y + 4, 17, BOARD_H - 8, 0x5b3826);
        pile(c, pileX(0), v.once, !v.kept);
        pile(c, pileX(1), v.going, v.kept);
        int y = BOARD_Y + BOARD_H - 11;
        flame(c, pileX(0) + 4, y, false); // it burns once and leaves ash
        c.rect(pileX(0) + 9, y + 4, 7, 2, 0x8d857e);
        c.rect(pileX(0) + 11, y + 3, 3, 1, 0xb5aca3);
        int x = pileX(1) + 8;
        for (int i = 0; i < 24; i++) { // it goes round and round
            double a = i * Math.PI / 12 - 1.1;
            if (i < 20) c.rect(x + Math.cos(a) * 7, y + 1 + Math.sin(a) * 5.5, 1, 1, 0xffe3a4);
        }
        double a = 20 * Math.PI / 12 - 1.1, tipX = x + Math.cos(a) * 7, tipY = y + 1 + Math.sin(a) * 5.5;
        c.line(tipX, tipY, tipX - 3, tipY - 1, 0xffe3a4);
        c.line(tipX, tipY, tipX, tipY - 3, 0xffe3a4);
        flame(c, x, y + (v.kept ? Math.sin(t * 5) * .6 : 0), true);
    }

    private static void flame(SceneCanvas c, double x, double y, boolean big) {
        int k = big ? 3 : 2;
        c.oval(x, y + 2, k, 3, 0xe74d17);
        c.poly(0xff8c1f, x - k, y + 2, x, y - 5, x + k + 1, y + 2);
        c.oval(x, y + 3, 1, 1, 0xffe08a);
    }

    /** 一摞炭，底下垫着那块石头；最上面不够一块的画一截。 */
    private static void pile(SceneCanvas c, int x, double charcoal, boolean now) {
        int floor = BOARD_Y + BOARD_H - 20;
        lump(c, new double[] {x + 1, floor - 9, 16, 9}, STONE, 1);
        int ground = floor - 10;
        if (charcoal < 0) { // it never burns through
            c.line(x + 3, ground - 14, x + 12, ground - 4, 0xc7503a, 2);
            c.line(x + 12, ground - 14, x + 3, ground - 4, 0xc7503a, 2);
            return;
        }
        for (int i = 0; i < Math.min(MOST, (int) Math.ceil(charcoal - 1e-6)); i++) {
            double share = Math.min(1, charcoal - i), bottom = ground - i * (LUMP - 1);
            c.push();
            c.clip(x, bottom - LUMP * share, 17, LUMP * share + 1);
            lump(c, new double[] {x + 2 + i % 2, bottom - LUMP + 1, 14, LUMP}, now ? PALE_COAL : COAL, i + 2);
            c.pop();
        }
    }

    // ---- 出来的石灰

    private static void lime(SceneCanvas c, View v) {
        c.poly(0x2b1b1e, 236, 104, 244, 104, 266, 124, 262, 130, 236, 112);
        c.poly(0x6b4a3c, 237, 105, 243, 105, 264, 124, 261, 128, 237, 110);
        c.oval(295, 141, 34, 5, 0x2f1f1d);
        face(c, LIME_X + 4, 138, LIME_W - 8, 8, TIMBER, 2);
        c.seed(44);
        int shown = (int) Math.min(16, Math.ceil(v.lime / 2.0) + (v.lime > 0 ? 1 : 0));
        int placed = 0;
        for (int row = 0; placed < shown; row++) {
            int in = 6 - row;
            if (in <= 0) break;
            for (int i = 0; i < in && placed < shown; i++, placed++) rock(c, 268 + row * 5 + i * 10, 134 - row * 7, 6, WHITE);
        }
        if (shown == 0) c.dotBox(LIME_X + 12, 126, LIME_W - 24, 11, 0x8a6d58);
    }

    private LimeScene() {}
}
