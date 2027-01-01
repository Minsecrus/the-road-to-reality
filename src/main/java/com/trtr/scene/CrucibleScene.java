package com.trtr.scene;

import java.util.List;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

/**
 * 坩埚炉的画面（docs/056 炉前看什么）：左边风箱，中间炉子，右边火色标尺和三只范。照 {@link View} 画一帧，不认游戏类，
 * 所以能在 SceneSheets 里直接看。坩埚里按实际成分画：脉石、带颜色的矿、烧黑的矿、炭、金属粒、液面、凝住的金属饼；
 * 颜色由调用的人给，这里不认是哪种金属。
 */
public final class CrucibleScene {
    /** 坩埚口的中心；横向收窄一点，炉口看着是圆的。 */
    private static final int PX = 178, PY = 60;
    private static final double KX = .84;
    public static final int SCALE_X = 244, SCALE_TOP = 10, SCALE_BOTTOM = 138;
    /** 坩埚里画得下的炭、火膛里画得下的炭和木柴。再多的看件数。 */
    public static final int POT_COAL = 8, BED_COAL = 8, BED_WOOD = 4;

    /** 锅里没化开的一种料：four 是四档配色，amount 是画几块（照体积折算）。coal 是木炭，gangue 是脉石。 */
    public record Stuff(int[] four, double amount, boolean coal, boolean gangue) {}

    /**
     * 坩埚。full 是装了几成，metal 是金属相的 mol，melted 是其中化过的，five 是这种金属的五档配色。
     * brim：再也装不进矿了。room 是还得给木炭留几块的位置，asking 是弹开了东西、让它们亮起来。
     */
    public record Pot(boolean open, boolean cracked, int heatsLeft, double full, List<Stuff> charge, double slag, double metal, double melted, boolean molten,
            int[] five, boolean brim, int room, boolean asking) {}

    /** 火膛。coal、wood 含正在烧的那一份；short 是还缺几份，wantsWood 说缺的是木柴。ash 是攒下几份灰。 */
    public record Hearth(boolean lit, boolean blown, int coal, int wood, int shortOf, boolean wantsWood, double ash, double stoked) {}

    /**
     * 一处放范的位置。shape 是空串就是空位；mold 是范还在（浇最后一次会碎），wear 是磨掉了几成。
     * cast 是铸件的五档配色，没有是 null；setting 1 是刚浇，0 是凝住了；pouring 是铜液还在往里流。
     * metal 不是 null 就画出这种金属能浇到哪里：sure、most 是几成，exact 是准数（已经化开）。
     */
    public record Die(String shape, boolean mold, boolean ghost, double wear, int[] cast, double setting, boolean pouring, int[] metal,
            double sure, double most, boolean exact) {
        public static final Die EMPTY = new Die("", false, false, 0, null, 0, false, null, 0, 0, false);
    }

    /** 炉边那只风箱怎么压：没有、手压、站上踏板踩、凸轮轴带。 */
    public enum Blower { NONE, HAND, TREADLE, SHAFT }

    /** sunk 是皮囊瘪了几成；press 是该压一下了。reach 是照现在的备料烧得到的炉温，need 是这锅料要的，没有要化的东西是 0。 */
    public record View(double kelvin, Pot pot, Hearth hearth, Blower blower, double sunk, boolean press, double reach, double need, List<Die> dies) {}

    /** 第几只范的框。 */
    public static int dieX() {
        return 261;
    }

    public static int dieY(int index) {
        return 5 + 49 * index;
    }

    public static final int DIE_W = 70, DIE_H = 40;

    public static void paint(SceneCanvas c, double t, View view) {
        body(c);
        if (view.blower != Blower.NONE) bellows(c, t, view.blower, view.sunk, view.press && view.sunk <= 0);
        hearth(c, t, view.hearth);
        pot(c, t, view.pot, view.hearth.lit, view.kelvin);
        fireScale(c, t, SCALE_X, SCALE_TOP, SCALE_BOTTOM, view.kelvin, view.reach, view.need > 0 ? new double[] {view.need} : new double[0]);
        for (int i = 0; i < view.dies.size(); i++) die(c, i, view.dies.get(i), view.kelvin);
        if (view.hearth.stoked > 0) c.glow(PX, 120, 60, 0xff8b17, .5 * view.hearth.stoked);
    }

    // ---- 炉身

    private static void body(SceneCanvas c) {
        c.push();
        c.translate(-8, -8);
        workshop(c);
        c.pop();
        c.seed(136);
        int[][] old = {{0x673327, 0x995036, 0xcc7746, 0xaf6038}, {0x66372c, 0x874330, 0xc96b42, 0x9c5538},
                {0x78382b, 0xb36140, 0xda8e5c, 0xca7348}, {0x653126, 0x9d4d32, 0xce7541, 0xb35e3c}};
        c.oval(PX, 141, 76, 8, 0x36211f);
        c.poly(0x372022, 122, 62, 132, 46, 224, 46, 234, 62, 234, 143, 122, 143);
        for (int i = 0; i < 6; i++) {
            int y = 62 + i * 13;
            for (int x = 122 - i % 2 * 16; x < 234; x += 33) {
                int left = Math.max(x, 122), w = Math.min(234, x + 33) - left;
                if (w > 3) brick(c, left, y, w - 1, 12, c.pick(old));
            }
        }
        c.rect(122, 138, 112, 3, 0x603326);
        c.rect(122, 141, 112, 2, 0x291c1e);
        arch(c, 138, 89, 80, 51, 0xb56039);
        arch(c, 139, 90, 78, 50, 0x66322a);
        arch(c, 142, 91, 72, 49, 0x432021);
        arch(c, 145, 94, 66, 45, 0x29151a);
        c.rect(144, 135, 68, 3, 0x90351c);
    }

    private static void bellows(SceneCanvas c, double t, Blower blower, double sunk, boolean press) {
        c.push();
        c.translate(9, -4);
        long top = 60 + Math.round(34 * Math.clamp(sunk, 0, 1));
        if (blower == Blower.SHAFT) { // 摇梁的拉杆连着转盘，皮囊瘪到底时销子正好转到最低
            double turn = Math.PI * (sunk - .5);
            wheel(c, 26, 24, 13, TIMBER, turn, 6);
            c.line(26 + 11 * Math.cos(turn), 24 + 11 * Math.sin(turn), 15, top - 11, 0x172029, 4);
            c.line(26 + 11 * Math.cos(turn), 24 + 11 * Math.sin(turn), 15, top - 11, 0x93a5a5, 2);
        }
        c.rect(11, 133, 77, 6, 0x3f251c);
        c.rect(11, 133, 77, 2, 0xab6430);
        for (int x : new int[] {19, 76}) {
            c.rect(x, 137, 10, 6, 0x3f2520);
            c.rect(x, 137, 7, 3, 0x955128);
        }
        c.rect(77, 110, 38, 12, 0x211924);
        c.rect(77, 111, 38, 8, 0x664132);
        c.rect(77, 112, 38, 3, 0xc88244);
        for (int x : new int[] {91, 107}) {
            c.rect(x, 108, 6, 16, 0x34202a);
            c.rect(x + 1, 109, 4, 13, 0x9b633a);
            c.rect(x + 1, 110, 4, 4, 0xffc05c);
        }
        int bottom = 128;
        c.poly(0x2b1920, 17, top, 83, 108, 84, 129, 18, 130);
        for (int i = 3; i >= 0; i--) {
            long a = Math.round(top + (bottom - top) * i / 4.0), b = Math.round(top + (bottom - top) * (i + 1) / 4.0);
            int j = 106 + 5 * i;
            double m = (a + b) / 2.0;
            c.poly(0x4b211f, 23, a, 80, j, 84, j + 6, 23, b, 14, m);
            c.poly(0xad5430, 24, a + 2, 78, j + 1, 80, j + 3, 15, m);
            c.poly(0x743024, 15, m, 80, j + 3, 20, b - 2);
            c.line(19, m - 1, 67, j, 0xda7741);
            c.line(24, b, 80, j + 5, 0x301a20);
        }
        c.poly(0x361b19, 3, top - 14, 12, top - 13, 89, 105, 87, 114, 4, top - 5);
        c.poly(0xa3612f, 4, top - 13, 10, top - 13, 89, 105, 88, 110, 4, top - 7);
        c.line(5, top - 14, 86, 104, 0xe4a14f, 2);
        for (double f : new double[] {.19, .8}) {
            long x = Math.round(4 + 83 * f), y = Math.round(top - 13 + (117 - top) * f);
            c.rect(x, y - 2, 6, 13, 0x423033);
            c.rect(x + 1, y - 2, 4, 9, 0x866350);
            c.rect(x + 1, y - 2, 4, 2, 0xffcd79);
            c.rect(x + 1, y + 4, 2, 2, 0xc49258);
        }
        c.rect(11, 127, 79, 7, 0x522a20);
        c.rect(11, 127, 79, 2, 0xd88a46);
        c.rect(11, 129, 77, 3, 0x97532a);
        for (int x : new int[] {17, 75}) {
            c.rect(x, 127, 6, 7, 0x382a2c);
            c.rect(x + 1, 127, 4, 5, 0x76635a);
            c.rect(x + 1, 127, 3, 2, 0xcbac81);
        }
        c.rect(80, 104, 11, 26, 0x372326);
        c.rect(81, 105, 8, 22, 0x865136);
        c.rect(81, 106, 8, 4, 0xd99d54);
        c.rect(82, 114, 5, 5, 0x3a2728);
        c.rect(83, 114, 3, 3, 0xd09a5c);
        if (blower == Blower.TREADLE) { // 踏板横搁在上板的尾端
            c.poly(0x341d1a, 0, top - 18, 30, top - 8, 32, top - 3, 2, top - 13);
            c.poly(0xcd8040, 1, top - 18, 30, top - 8, 31, top - 5, 2, top - 15);
            c.line(2, top - 18, 29, top - 9, 0xf3ba74);
            for (int i = 0; i < 4; i++) c.line(6 + i * 6, top - 16 + i * 2, 7 + i * 6, top - 13 + i * 2, 0x663622);
        }
        if (press) { // 光烧炭够不着：把压下去的手柄描出来
            c.faded(.55 + .4 * Math.sin(t * 4), () -> {
                c.dots(2, 84, 86, 112, HINT, 2);
                c.dots(2, 90, 86, 116, HINT, 2);
                c.line(24, 62, 24, 72, 0xffdc8a, 2);
                c.line(20, 69, 24, 73, 0xffdc8a, 2);
                c.line(28, 69, 24, 73, 0xffdc8a, 2);
            });
        }
        c.pop();
    }

    // ---- 火膛

    private static void hearth(SceneCanvas c, double t, Hearth h) {
        int coal = Math.min(BED_COAL, h.coal), wood = Math.min(BED_WOOD, h.wood);
        if (h.lit && h.coal + h.wood > 0) {
            c.push();
            c.translate(-2, -6);
            fire(c, t, h.blown);
            c.pop();
        } else {
            c.seed(61);
            for (int i = 0; i < 7; i++) rock(c, c.random(150, 206), c.random(131, 134), c.random(2, 3), CINDER);
        }
        for (int j = 0; j < wood; j++) bedWood(c, j);
        for (int j = 0; j < coal; j++) bedCoal(c, j, h.lit ? EMBER : COAL);
        if (h.shortOf > 0) {
            c.faded(.45 + .12 * Math.sin(t * 3), () -> {
                int from = h.wantsWood ? wood : coal;
                for (int j = from; j < Math.min(h.wantsWood ? BED_WOOD : BED_COAL, from + h.shortOf); j++) {
                    if (h.wantsWood) {
                        bedWood(c, j);
                        c.dotBox(148 + j % 2 * 28, 127 - 7 * (j >> 1), 30, 9, HINT);
                    } else {
                        bedCoal(c, j, COAL_GHOST);
                        c.dotBox(146 + j * 7, 126 - j % 2 * 4, 12, 11, HINT);
                    }
                }
            });
        }
        ash(c, h.ash);
    }

    private static void bedWood(SceneCanvas c, int j) {
        log(c, 150 + j % 2 * 28, 129 - 7 * (j >> 1), 27, 6);
    }

    private static void bedCoal(SceneCanvas c, int j, int[] p) {
        rock(c, 152 + j * 7, 132 - j % 2 * 4, 5, p);
    }

    /** 炉口右边扒出来的灰堆，够一份时里面有没烧透的白渣。 */
    private static void ash(SceneCanvas c, double portions) {
        if (portions <= 0) return;
        long high = Math.round(Math.clamp(portions, 0, 1.6) * 8) + 1;
        for (int i = 0; i <= high; i++) {
            long w = Math.round(13 - i * .7);
            c.rect(224 - w, 145 - i, w * 2, 1, i == high ? 0xd5cdc4 : i % 3 == 0 ? 0xaba299 : 0x9d948c);
        }
        c.rect(211, 146, 27, 1, 0x3a2a26);
        if (portions < 1) return;
        c.seed(19);
        for (int i = 0; i < 9; i++) c.rect(c.random(215, 231), c.random((int) (147 - high), 143), 2, 1, c.pick(0x746b66, 0xc8c0b6, 0xded7cc));
    }

    // ---- 坩埚

    private static void ring(SceneCanvas c, double dx, double dy, double w, double h, int rgb) {
        c.oval(PX + Math.round(dx * KX), PY + dy, Math.round(w * KX), h, rgb);
    }

    private static void pot(SceneCanvas c, double t, Pot pot, boolean lit, double kelvin) {
        int[] shell = hot(new int[] {0x3d1e20, 0x763629, 0xa04028, 0xc65c36, 0xe78648}, kelvin - 180);
        if (pot.open) { // 盖子掀在后面
            int[][] lid = {{-22, 56, 31, 0x291b20}, {-23, 54, 29, 0x995438}, {-24, 53, 27, 0xcd8052}, {-24, 49, 25, 0x743b30},
                    {-23, 46, 23, 0x9a4e32}, {-22, 39, 19, 0x803d2e}, {-21, 32, 15, 0x733526}, {-19, 24, 13, 0x582728}};
            for (int[] q : lid) ring(c, 0, q[0], q[1], q[2], q[3]);
            c.rect(170, 3, 17, 5, 0x633729);
            c.rect(172, 3, 13, 2, 0xc5834c);
        }
        ring(c, 0, 14, 65, 22, shell[0]);
        ring(c, 0, 9, 64, 24, shell[1]);
        ring(c, 0, 6, 64, 23, shell[2]);
        ring(c, 0, 2, 64, 25, shell[3]);
        ring(c, 0, 0, 64, 25, shell[4]);
        ring(c, 0, 0, 59, 23, shell[3]);
        ring(c, 0, 0, 56, 21, 0x6f271c);
        ring(c, 0, 2, 54, 20, 0x502020);
        if (!pot.open) {
            closed(c, lit, kelvin);
            wear(c, pot);
            return;
        }
        ring(c, 0, 3, 52, 18, 0x341b20);
        if (pot.full <= .003) ring(c, 0, 3, 48, 17, 0x381c21); else inside(c, t, pot, kelvin);
        wear(c, pot);
    }

    private static void closed(SceneCanvas c, boolean lit, double kelvin) {
        int[] lid = hot(new int[] {0x4a2222, 0x803d2e, 0xb4643b, 0xde9355, 0xeca260}, kelvin - 260);
        double[][] rings = {{1, 60, 23, 0}, {-3, 60, 24, 1}, {-5, 60, 24, 2}, {-7, 59, 23, 3}, {-8, 58, 22, 2},
                {-9, 48, 18, 1}, {-8, 46, 17, 3}, {-8, 42, 15, 2}, {-9, 24, 9, 1}, {-9, 21, 8, 2}};
        for (double[] q : rings) ring(c, 0, q[0], q[1], q[2], lid[(int) q[3]]);
        for (int x : new int[] {165, 186}) {
            c.rect(x, 37, 6, 15, lid[0]);
            c.rect(x + 1, 36, 4, 13, lid[2]);
            c.rect(x + 1, 36, 1, 12, lid[4]);
        }
        c.rect(165, 33, 27, 7, lid[0]);
        c.rect(165, 32, 27, 5, lid[2]);
        c.rect(166, 32, 25, 2, lid[4]);
        if (lit && kelvin > 1000) for (int dx : new int[] {-46, 46}) c.glow(PX + dx, 61, 13, Pal.fire(kelvin), .45);
    }

    /** 坩埚沿上的细纹：快到寿命时起，裂开时一道通到底。 */
    private static void wear(SceneCanvas c, Pot pot) {
        int dark = 0x1c0f12;
        if (pot.heatsLeft <= 5) {
            c.line(139, 75, 143, 82, dark);
            c.line(143, 82, 141, 87, dark);
        }
        if (pot.heatsLeft <= 2) c.line(212, 77, 209, 85, dark);
        if (!pot.cracked) return;
        c.line(160, 79, 157, 88, dark, 2);
        c.line(157, 88, 163, 95, dark, 2);
        c.line(163, 95, 160, 104, dark, 2);
        c.line(157, 88, 150, 92, dark);
        c.line(163, 95, 170, 98, dark);
    }

    /** 金属化着时的颜色：烧到发光的看火色，锡、铅这类低温就化的是它自己的亮光。 */
    private static int wet(int[] five, double kelvin, int tone, double more) {
        return mix(five[tone], Pal.fire(kelvin + more), Math.clamp((kelvin - 760) / 480, 0, .97));
    }

    /** 化着的金属，五档。 */
    private static int[] liquid(int[] five, double kelvin) {
        int[] out = new int[five.length];
        for (int i = 0; i < out.length; i++) out[i] = wet(five, kelvin, i, (i - 2) * 110);
        return out;
    }

    private static void inside(SceneCanvas c, double t, Pot pot, double kelvin) {
        double full = Math.clamp(pot.full, .05, 1), grow = Math.clamp(.62 + full * .62, .62, 1);
        long drop = Math.round((1 - Math.clamp(full * 1.7, 0, 1)) * 6);
        int[] slag = hot(SLAG, kelvin - 120, .34);
        long chips = Math.round(Math.clamp(pot.slag / 3, 0, 20));
        double carbon = 0;
        for (Stuff stuff : pot.charge) if (stuff.coal) carbon += stuff.amount;
        c.seed(958);
        if (pot.molten) {
            double y = 4 + drop;
            ring(c, 0, y, 52 * grow, 18 * grow, wet(pot.five, kelvin, 1, -150));
            ring(c, 0, y, 50 * grow, 16 * grow, wet(pot.five, kelvin, 2, -60));
            ring(c, 0, y, 46 * grow, 15 * grow, wet(pot.five, kelvin, 3, 30));
            ring(c, 0, y, 42 * grow, 13 * grow, wet(pot.five, kelvin, 3, 90));
            for (int j = 0; j < 18; j++) {
                c.rect(PX + c.random(-28, 16) * grow + 4 * Math.sin(t * 2 + j), 64 + drop + c.random(-9, 9) * grow, c.random(3, 12), 1,
                        c.pick(wet(pot.five, kelvin, 3, 60), wet(pot.five, kelvin, 4, 200), mix(pot.five[4], 0xfff4a0, .6)));
            }
            rim(c, chips, slag, grow, drop);
            for (int j = 0; j < Math.min(6, carbon / 3); j++) rock(c, PX + c.random(-24, 24), 62 + drop + c.random(-6, 6), 3, COAL);
            c.glow(PX, 65, 46, mix(pot.five[3], 0xff8c26, Math.clamp((kelvin - 760) / 480, 0, 1)), kelvin > 900 ? .45 : .18);
            return;
        }
        boolean caked = pot.melted > .5;
        if (caked) cake(c, pot, hot(pot.five, kelvin - 60), grow, drop, chips, slag);
        // 脉石先画在底下，矿、黑料盖在上面，炭最后；凝住的金属饼上只有新加的料，旧渣都在边上
        double sum = 0;
        for (Stuff stuff : pot.charge) if (!caked || !stuff.gangue) sum += stuff.amount;
        double press = Math.min(1, 110 / Math.max(1, sum));
        for (int layer = 0; layer < 3; layer++) {
            for (Stuff stuff : pot.charge) {
                if ((stuff.coal ? 2 : stuff.gangue ? 0 : 1) != layer || caked && stuff.gangue) continue;
                int[] p = hot(stuff.four, kelvin - 380, stuff.coal ? .4 : .22);
                for (int i = 0; i < Math.round(stuff.amount * press); i++) {
                    double a = c.random() * Math.PI * 2, d = Math.sqrt(c.random());
                    rock(c, PX + Math.cos(a) * d * 45 * KX * grow, 63 + drop + Math.sin(a) * d * 14 * grow, c.random(3, 6), p);
                }
            }
        }
        beads(c, pot, kelvin, grow, drop);
        if (pot.room > 0) {
            int want = Math.min(POT_COAL, pot.room);
            c.faded(pot.asking ? .95 : .42 + .1 * Math.sin(t * 3), () -> {
                for (int i = 0; i < want; i++) {
                    double x = PX - 24 + i * 48.0 / Math.max(1, want - 1), y = 58 + drop + i % 2 * 9;
                    rock(c, x, y, 5, COAL_GHOST);
                    c.dotBox(x - 6, y - 6, 12, 11, HINT);
                }
            });
        } else if (pot.brim) { // 装满了：料堆冒出锅沿
            Stuff most = pot.charge.stream().max(java.util.Comparator.comparingDouble(Stuff::amount)).orElse(null);
            c.seed(77);
            if (most != null) for (int i = 0; i < 13; i++) rock(c, PX - 40 + i * 6.6, 51 - Math.round(9 * Math.sin(Math.PI * i / 12)), c.random(4, 6), hot(most.four, kelvin - 380, .3));
        }
        if (kelvin > 800) c.glow(PX, 70, 62, Pal.fire(kelvin), Math.clamp((kelvin - 800) / 3200, 0, .2));
    }

    private static void rim(SceneCanvas c, long chips, int[] p, double grow, double drop) {
        for (int j = 0; j < chips; j++) {
            double a = 2.9 + j * (Math.PI * 1.9 / 20);
            rock(c, PX + 47 * KX * grow * Math.cos(a), 63 + drop + 14 * grow * Math.sin(a), c.random(3, 5), p);
        }
    }

    /** 化过又凝住的：一整块，边上留着旧液面的圈，中间一个缩孔。 */
    private static void cake(SceneCanvas c, Pot pot, int[] p, double grow, double drop, long chips, int[] slag) {
        double q = Math.clamp(.45 + pot.melted / 60, .45, 1) * grow, y = 4 + drop;
        ring(c, 0, y, 54 * q, 19 * q, p[0]);
        ring(c, 0, y, 51 * q, 17 * q, p[1]);
        ring(c, 0, y, 48 * q, 16 * q, p[3]);
        ring(c, 0, y, 45 * q, 14.5 * q, p[1]);
        ring(c, 0, y, 43 * q, 13.5 * q, p[2]);
        for (int j = 0; j < 16; j++) c.rect(PX + c.random(-26, 20) * q, 64 + drop + c.random(-8, 8) * q, c.random(2, 9), 1, c.pick(p[1], p[3], p[2]));
        ring(c, 0, y + 1, 13 * q, 4 * q, p[1]);
        ring(c, 0, y + 2, 9 * q, 2.5 * q, p[0]);
        c.line(PX - 22 * q, 58 + drop, PX - 8 * q, 61 + drop, p[4]);
        rim(c, chips, slag, grow, drop);
    }

    /** 还原出来、还没汇成一片的金属粒：圆的，一点高光。 */
    private static void beads(SceneCanvas c, Pot pot, double kelvin, double grow, double drop) {
        double loose = Math.max(0, pot.metal - pot.melted);
        int[] p = hot(new int[] {pot.five[0], pot.five[1], pot.five[3], pot.five[4]}, kelvin + 40, .45);
        for (int i = 0; i < Math.min(26, loose * .62); i++) {
            double a = c.random() * Math.PI * 2, d = Math.sqrt(c.random()) * .92;
            double x = PX + Math.cos(a) * d * 43 * KX * grow, y = 62 + drop + Math.sin(a) * d * 13 * grow;
            int k = c.random(3, 5);
            c.oval(x, y, k, k - 1, p[0]);
            c.oval(x, y, k - 1, k - 2, p[2]);
            c.rect(x - 2, y - 2, 3, 1, mix(p[3], 0xfff3cf, .6));
            c.rect(x - 2, y - 1, 1, 1, mix(p[3], 0xfff3cf, .6));
        }
    }

    // ---- 范

    private static void die(SceneCanvas c, int index, Die die, double kelvin) {
        int x = dieX(), y = dieY(index), w = DIE_W, h = 36;
        c.rect(x - 1, y + 33, w + 2, 9, 0x381e20);
        face(c, x - 1, y + 2, w + 2, 36, TIMBER);
        if (die.shape.isEmpty()) {
            c.faded(.5, () -> c.dotBox(x + 4, y + 6, w - 9, 27, HINT));
            return;
        }
        if (die.ghost) c.faded(.55, () -> CastArt.mold(c, die.shape, x, y, w, h, FIRED));
        else if (die.mold) CastArt.mold(c, die.shape, x, y, w, h, FIRED);
        else shards(c, x, y, w, h);
        if (die.wear > 0) cracks(c, x, y, w, h, die.wear);
        if (die.cast != null) {
            CastArt.metal(c, die.shape, x, y, w, h, hotCast(die, kelvin));
        } else if (die.metal != null && die.most > .01) {
            preview(c, die, kelvin, x, y, w, h);
        }
        if (die.setting <= 0) return;
        double glow = Math.clamp((kelvin - 760) / 480, .15, 1);
        c.glow(x + w / 2.0, y + 18, 36, 0xff9f22, .5 * die.setting * glow);
        if (!die.pouring) return;
        c.line(222, 62, x + 12, y + 15, wet(die.cast, kelvin, 1, -200), 5);
        c.line(222, 62, x + 12, y + 15, wet(die.cast, kelvin, 3, 40), 3);
        c.line(222, 62, x + 12, y + 15, wet(die.cast, kelvin, 4, 200));
    }

    /** 刚浇进去的和炉里一样亮，凝固时慢慢暗下来。 */
    private static int[] hotCast(Die die, double kelvin) {
        if (die.setting <= 0) return die.cast;
        int[] out = liquid(die.cast, kelvin);
        for (int i = 0; i < out.length; i++) out[i] = mix(die.cast[i], out[i], .35 + .65 * die.setting);
        return out;
    }

    /** 照现在的料能浇到哪里：准数到 sure 为止，sure 到 most 之间是看成色估不准的一截。 */
    private static void preview(SceneCanvas c, Die die, double kelvin, int x, int y, int w, int h) {
        double[] span = CastArt.span(die.shape, w, h);
        double left = x + span[0], wide = span[1] - span[0];
        part(c, die, x, y, w, h, x, left + wide * die.sure, die.exact ? .8 : .5, die.exact ? liquid(die.metal, kelvin) : die.metal);
        if (die.most > die.sure) {
            part(c, die, x, y, w, h, left + wide * die.sure, left + wide * die.most, .24, die.metal);
            for (int q = 0; q < 22; q += 2) c.rect(left + wide * die.most, y + 7 + q, 1, 1, 0xffe6ae);
        }
        if (die.sure < 1) for (int q = 0; q < 24; q++) c.rect(left + wide * die.sure, y + 6 + q, 1, 1, q % 4 < 2 ? 0xfff3c9 : 0x7a3a22);
        for (int q = 0; q < wide * die.sure; q += 4) c.rect(left + q, y + 31, 2, 1, 0xffd185);
    }

    private static void part(SceneCanvas c, Die die, int x, int y, int w, int h, double from, double to, double alpha, int[] p) {
        if (to <= from) return;
        c.push();
        c.clip(from, y, to - from, h);
        c.faded(alpha, () -> CastArt.metal(c, die.shape, x, y, w, h, p));
        c.pop();
    }

    /** 用旧的范：边沿崩口，裂纹从角上往里走。 */
    private static void cracks(SceneCanvas c, int x, int y, int w, int h, double wear) {
        int dark = 0x3b1a1c;
        int[][] lines = {{3, 4, 9, 9}, {w - 4, h - 5, w - 11, h - 9}, {w - 5, 3, w - 9, 8}, {4, h - 6, 8, h - 10}, {9, 9, 8, 13}, {w - 11, h - 9, w - 16, h - 8}, {w - 9, 8, w - 15, 9}};
        for (int i = 0; i < Math.round(wear * lines.length); i++) c.line(x + lines[i][0], y + lines[i][1], x + lines[i][2], y + lines[i][3], dark);
    }

    /** 浇最后一件时碎了的范：几片碎陶，铸件搁在中间。 */
    private static void shards(SceneCanvas c, int x, int y, int w, int h) {
        for (int[] q : new int[][] {{4, 5, 22, 3, 15, 13}, {w - 25, 4, w - 5, 7, w - 14, 12}, {6, h - 6, 24, h - 4, 12, h - 13}, {w - 22, h - 5, w - 6, h - 8, w - 13, h - 14}}) {
            c.poly(FIRED[0], x + q[0], y + q[1], x + q[2], y + q[3], x + q[4], y + q[5]);
            c.poly(FIRED[2], x + q[0] + 2, y + q[1], x + q[2] - 2, y + q[3], x + q[4], y + q[5] - 1);
        }
    }

    /** 一种颜色的矿或化合物：从描边到高光四档。 */
    public static int[] four(int rgb) {
        return new int[] {mix(rgb, 0x14101a, .78), mix(rgb, 0x1a1418, .5), mix(rgb, 0x1a1418, .12), mix(rgb, 0xfff8e0, .38)};
    }

    /** 一种金属：描边、暗面、本色、亮面、高光。 */
    public static int[] five(int rgb) {
        return new int[] {mix(rgb, 0x1a1016, .68), mix(rgb, 0x1a1016, .42), mix(rgb, 0x1a1016, .1), mix(rgb, 0xfff4dc, .3), mix(rgb, 0xfffaf0, .66)};
    }

    private CrucibleScene() {}
}
