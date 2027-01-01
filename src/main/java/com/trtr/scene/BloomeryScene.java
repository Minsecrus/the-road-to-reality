package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryRules.Outcome;
import com.trtr.scene.CrucibleScene.Blower;

/**
 * 块炼炉界面那幅画：一根剖开的竖井，一层炭一层矿往下走，走到哪一步看颜色；炉缸里积着渣，托着铁坯。左边风箱，右边炉门、出渣口、
 * 火色标尺和照这样炼下去会得到什么。只用 JDK，输入是一份 {@link View}。
 */
public final class BloomeryScene {
    public static final int SCALE_X = 268, SCALE_TOP = 10, SCALE_BOTTOM = 138;
    /** 竖井的左右壁，料柱的底，一格内膛画多高。 */
    public static final int LEFT = 140, RIGHT = 206, FLOOR = 113, CELL = 20;
    private static final double LAYER = (double) CELL / BloomeryRules.LAYERS_PER_CELL;
    private static final int BED = 139, FLOODED = 121;
    private static final int[] RUST = {0x3d1713, 0x74291b, 0xa8452a, 0xd4744a}, REDUCED = {0x14131a, 0x28262e, 0x45414b, 0x706a74}, LIME = {0x6f6459, 0xa89c8c, 0xd6ccb9, 0xf6efdd};
    private static final int[][] WALL = {{0x512928, 0x925039, 0xbf7451, 0xa85b3a}, {0x5e302a, 0x874031, 0xbf6443, 0x9e4b35}, {0x6c322a, 0xa94c32, 0xcd6c3e, 0xa45c37}};

    /**
     * 一层料。kelvin 是这一层的热，metal 是矿里的铁有几成已经成了金属，black 是有几成夺走了一部分氧（发黑）。
     */
    public record Layer(int fuel, int ore, int flux, double kelvin, double metal, double black) {}

    /** 一只接在风口上的风箱；sunk 是皮囊瘪了几成。 */
    public record Bellow(Blower blower, double sunk) {}

    /**
     * @param height   内膛几格高；0 是没砌好
     * @param fallen   料柱往下坐了几成层高
     * @param ghost    拿着、指着的料会码成的那一层，没有是 null；onTop 是另起一层，不然是添进最上面那层
     * @param missing  还缺几块炭，画在料柱顶上
     * @param slag     渣面，1 是淹到风口
     * @param bloomMol 炉缸里的铁坯有多少金属铁
     * @param willMol  照这样炼完会有多少；will 是炼成什么，NONE 是还说不上
     * @param rake     渣该放了
     * @param taps     这一炉一共要放几次
     * @param press    没有风，该压一下
     * @param needs    要的火色，K；reach 是这几只风箱压着烧得到的
     */
    public record View(double kelvin, boolean lit, int height, List<Layer> layers, double fallen, Layer ghost, boolean onTop, int missing, double slag, double bloomMol,
            double willMol, Outcome will, boolean doorOpen, boolean rake, int taps, List<Bellow> bellows, boolean press, double[] needs, double reach) {}

    /** 炉口在画面里多高。 */
    public static int mouthY(int height) {
        return FLOOR - CELL * height;
    }

    /** 第二、第三只风箱的小图；左上角。 */
    public static int spareX(int index) {
        return 14 + 50 * (index - 1);
    }

    public static final int SPARE_Y = 6, SPARE_W = 46, SPARE_H = 42;

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        blowers(c, t, v);
        shaft(c, t, v);
        hearth(c, t, v);
        walls(c, t, v);
        fireScale(c, t, SCALE_X, SCALE_TOP, SCALE_BOTTOM, v.kelvin, v.reach, v.needs);
        promise(c, v);
    }

    // ---- 风箱

    private static void blowers(SceneCanvas c, double t, View v) {
        if (v.bellows.isEmpty()) {
            c.faded(.34, () -> CrucibleScene.bellows(c, t, Blower.HAND, 0, false));
            c.dotBox(12, 46, 104, 96, HINT);
            return;
        }
        for (int i = 1; i < Math.min(3, v.bellows.size()); i++) {
            Bellow each = v.bellows.get(i);
            face(c, spareX(i) - 2, SPARE_Y - 2, SPARE_W + 4, SPARE_H + 4, TIMBER);
            c.rect(spareX(i), SPARE_Y, SPARE_W, SPARE_H, 0x573628);
            c.push();
            c.clip(spareX(i), SPARE_Y, SPARE_W, SPARE_H);
            c.translate(spareX(i) - 2, SPARE_Y - 13);
            c.scale(.38, .38);
            CrucibleScene.bellows(c, t, each.blower, each.sunk, false);
            c.pop();
        }
        Bellow main = v.bellows.getFirst();
        CrucibleScene.bellows(c, t, main.blower, main.sunk, v.press && main.sunk <= 0 && main.blower != Blower.SHAFT);
    }

    // ---- 竖井和料柱

    private static void shaft(SceneCanvas c, double t, View v) {
        int mouth = mouthY(Math.max(1, v.height));
        c.rect(LEFT - 2, mouth - 2, RIGHT - LEFT + 4, 146 - mouth, 0x17131a);
        c.seed(91);
        for (int y = mouth; y < FLOOR; y += 9) for (int x = LEFT + (y / 9 % 2) * 9; x < RIGHT - 8; x += 19) brick(c, x, y, 18, 8, new int[] {0x1c161b, 0x2c1e22, 0x3a2527, 0x322125});
        double heat = Math.clamp((v.kelvin - 760) / 560, 0, 1);
        if (heat > 0) c.glow(173, FLOOR + 6, 90, glowing(v.kelvin), .6 * heat);
        int n = v.layers.size();
        c.push();
        c.clip(LEFT, 0, RIGHT - LEFT, FLOOR + 3);
        for (int i = 0; i < n; i++) stripe(c, v.layers.get(i), FLOOR - LAYER * (i - v.fallen), i, v.lit);
        c.pop();
        double top = FLOOR - LAYER * (n - v.fallen);
        if (v.ghost != null) {
            double at = v.onTop || n == 0 ? top : top + LAYER;
            c.faded(.55 + .12 * Math.sin(t * 3), () -> stripe(c, v.ghost, at, v.onTop ? n : n - 1, false));
            c.dotBox(LEFT + 1, at - LAYER - 1, RIGHT - LEFT - 3, LAYER + 1, HINT);
        } else if (v.missing > 0) {
            int rows = Math.min((int) Math.ceil(v.missing / 2.0), Math.max(1, v.height * BloomeryRules.LAYERS_PER_CELL - n));
            c.faded(.5 + .12 * Math.sin(t * 3), () -> {
                for (int row = 0; row < rows; row++) band(c, COAL_GHOST, top - LAYER * (row + 1), LAYER, 40 + row);
            });
            c.dotBox(LEFT + 1, top - LAYER * rows - 1, RIGHT - LEFT - 3, LAYER * rows, HINT);
        }
        if (v.lit) {
            smoke(c, t, 173, mouth - 2, v.kelvin < 800, 7);
            if (v.kelvin > 1150) for (int i = 0; i < 6; i++) { // carbon monoxide burning blue and yellow at the mouth
                double high = 5 + 3 * Math.sin(t * 7 + i * 2);
                c.rect(152 + i * 8, top - LAYER - high, 2, high, i % 2 == 0 ? 0xffb548 : 0x6f8fd8);
            }
        }
    }

    /** 照出去的光：再热也是橙的，不把砖照成灰白。 */
    private static int glowing(double kelvin) {
        return fire(Math.min(kelvin, 1330));
    }

    /** 一层：下面是炭，上面是矿，熔剂是白的几粒。 */
    private static void stripe(SceneCanvas c, Layer layer, double floor, int index, boolean lit) {
        double k = lit ? layer.kelvin - 90 : Math.min(layer.kelvin, 1000) - 90, coal = layer.fuel == 0 ? 0 : layer.ore + layer.flux == 0 ? LAYER : LAYER / 2;
        if (coal > 0) band(c, hot(COAL, k, .74), floor - coal, coal, index);
        if (layer.ore > 0) {
            int[] own = new int[4];
            for (int i = 0; i < 4; i++) own[i] = mix(mix(RUST[i], REDUCED[i], layer.black), IRON[Math.min(4, i + 1)], layer.metal * .85);
            band(c, hot(own, k, .62), floor - LAYER, LAYER - coal, index + 50);
        }
        if (layer.flux > 0) {
            int[] white = hot(LIME, k, .5);
            c.seed(900 + index);
            for (int i = 0; i < 5 * layer.flux; i++) c.rect(c.random(LEFT + 1, RIGHT - 4), floor - LAYER + c.random(0, 1), c.random(2, 3), 2, white[c.random(2, 3)]);
        }
    }

    /** 一条碎块铺成的带子：底是暗的，上沿参差，亮面错开。 */
    private static void band(SceneCanvas c, int[] p, double top, double high, int seed) {
        c.seed(700 + seed * 37);
        c.rect(LEFT, top, RIGHT - LEFT, high, p[1]);
        for (int x = LEFT; x < RIGHT; ) {
            int wide = c.random(3, 6);
            c.rect(x, top + (c.random(0, 3) == 0 ? 1 : 0), Math.min(wide - 1, RIGHT - x), Math.max(1, high - 1), c.pick(p[1], p[2], p[2]));
            if (high > 1.5) c.rect(x, top, Math.min(wide - 2, RIGHT - x), 1, p[c.random(2, 3)]);
            c.rect(x + wide - 1, top, 1, high, p[0]);
            x += wide;
        }
    }

    // ---- 炉缸

    private static void hearth(SceneCanvas c, double t, View v) {
        double k = v.kelvin;
        boolean runny = k >= BloomeryRules.SLAG_FREEZE_K;
        c.rect(LEFT - 2, FLOOR + 3, RIGHT - LEFT + 4, BED - FLOOR, mix(0x1a1318, glowing(k), Math.clamp((k - 900) / 1100, 0, .4)));
        if (v.lit && v.kelvin > 900) c.glow(156, 116, 30, glowing(k), .7);
        c.seed(12);
        for (int i = 0; i < 9; i++) rock(c, c.random(LEFT + 3, RIGHT - 4), BED - c.random(0, 2), c.random(2, 3), hot(COAL, k, .8));
        double level = Math.clamp(v.slag, 0, 1.05);
        if (level > .01) {
            double top = BED - (BED - FLOODED) * level;
            int[] p = hot(SLAG, runny ? 1290 : k, .82);
            c.rect(LEFT - 1, top, RIGHT - LEFT + 2, BED + 1 - top, p[1]);
            c.rect(LEFT - 1, top, RIGHT - LEFT + 2, 2, p[runny ? 3 : 2]);
            for (int i = 0; i < 6; i++) {
                double x = LEFT + 4 + (i * 13 + (runny ? t * 3 : 0)) % (RIGHT - LEFT - 12);
                c.rect(x, top + 3 + i * 7 % Math.max(1, BED - top - 4), 7, 1, runny ? p[2] : p[0]);
            }
        }
        // the line the slag must not reach: the lip of the tuyere
        c.dots(LEFT, FLOODED, RIGHT, FLOODED, v.rake ? 0xff8a5a : 0x9a6b52, v.rake ? 3 : 5);
        if (v.willMol > .5 && v.willMol > v.bloomMol + .5) { // what it will have grown to
            double r = radius(v.willMol);
            int rgb = v.will == Outcome.COLD || v.will == Outcome.NONE ? 0xff8a70 : v.will == Outcome.STEELY ? 0xcfe8ff : HINT;
            for (int i = 0; i < 40; i++) {
                if (i % 3 == 2) continue;
                double a = i * Math.PI / 20;
                c.rect(173 + Math.cos(a) * r * 1.5, 128 + Math.sin(a) * Math.min(10, r * .7), 1, 1, rgb);
            }
        }
        if (v.bloomMol > .05) bloom(c, 173, 128, radius(v.bloomMol), hot(IRON, k - 120, .72), 0);
    }

    private static double radius(double mol) {
        return Math.clamp(3.2 * Math.cbrt(mol * 1.6), 4, 19);
    }

    /** 一团海绵铁：坑坑洼洼，夹着渣。pits 多了就是结瘤。 */
    private static void bloom(SceneCanvas c, double x, double y, double r, int[] p, int pits) {
        double h = Math.min(10, r * .7);
        c.oval(x, y + 1, r * 1.5, h, p[0]);
        c.oval(x, y, r * 1.5 - 1, h - 1, p[1]);
        c.oval(x - r * .2, y - 1, r * 1.1, Math.max(1, h * .66), p[2]);
        c.oval(x - r * .4, y - 2, r * .6, Math.max(1, h * .34), p[3]);
        c.seed(23);
        for (int i = 0; i < r * (pits > 0 ? 2.4 : 1.3); i++) c.rect(x + c.random(-(int) (r * 1.2), (int) (r * 1.1)), y + c.random(-(int) (h * .6), (int) (h * .6)), c.random(1, 3), 1, c.pick(p[0], SLAG[1], p[4]));
    }

    // ---- 炉壁、风口、炉门、出渣口

    private static void walls(SceneCanvas c, double t, View v) {
        int mouth = mouthY(Math.max(1, v.height));
        c.seed(136);
        for (int[] side : new int[][] {{118, LEFT}, {RIGHT, 230}}) {
            c.rect(side[0], mouth - 3, side[1] - side[0], 147 - mouth, 0x3b2422);
            int row = 0;
            for (int y = 140; y > mouth - 3; y -= 10, row++) {
                int top = Math.max(mouth - 3, y - 10), high = y - top;
                if (high < 4) continue;
                int cut = side[0] + (row % 2 == 0 ? 13 : 8);
                brick(c, side[0], top, cut - side[0], high, WALL[row % 3]);
                brick(c, cut, top, side[1] - cut, high, WALL[(row + 1) % 3]);
            }
        }
        face(c, 114, mouth - 6, 30, 4, IRON, 1);
        face(c, 202, mouth - 6, 32, 4, IRON, 1);
        c.rect(112, 140, 122, 6, 0x3b2422);
        for (int x = 112; x < 232; x += 24) brick(c, x, 140, 23, 6, WALL[x / 24 % 3]);
        // the clay nozzle the bellows blow through
        c.poly(0x2b1b1e, 116, 104, 142, 107, 144, 115, 116, 120);
        c.poly(0xb9845f, 117, 105, 141, 108, 143, 114, 117, 118);
        c.poly(0xe0b184, 117, 105, 141, 108, 141, 109, 117, 109);
        if (v.lit && !v.bellows.isEmpty()) c.glow(144, 111, 13, 0xffd27a, .35 + .5 * v.bellows.getFirst().sunk);
        for (int i = 1; i < Math.min(3, v.bellows.size()); i++) { // the others come in from the back
            c.oval(150 + i * 16, 110, 4, 3, 0x2b1b1e);
            c.oval(150 + i * 16, 110, 3, 2, v.lit ? 0xffcf74 : 0x8a5b41);
        }
        door(c, v);
        notch(c, t, v);
    }

    private static void door(SceneCanvas c, View v) {
        if (v.doorOpen) {
            c.rect(204, 97, 28, 24, 0x2b1b1e);
            c.rect(204, 99, 26, 20, mix(0x1a1216, fire(v.kelvin), Math.clamp((v.kelvin - 850) / 700, 0, .8)));
            if (v.kelvin > 850) c.glow(216, 109, 20, glowing(v.kelvin), .6);
            brick(c, 238, 121, 24, 20, WALL[1]);
            c.oval(250, 131, 3, 3, IRON[0]);
            c.oval(250, 131, 2, 2, IRON[3]);
        } else {
            c.rect(206, 96, 25, 26, 0x2b1b1e);
            brick(c, 207, 97, 23, 24, WALL[2]);
            c.rect(206, 96, 25, 1, 0xc9a27c); // a dry joint: this one brick is not mortared in
            c.rect(206, 121, 25, 1, 0xc9a27c);
            c.oval(218, 109, 4, 4, IRON[0]);
            c.oval(218, 109, 3, 3, IRON[3]);
            c.oval(218, 109, 1, 1, WALL[2][0]);
        }
    }

    /** 出渣口和外面那条沟；渣该放了口子就亮。 */
    private static void notch(SceneCanvas c, double t, View v) {
        c.rect(205, 127, 28, 11, 0x2b1b1e);
        boolean full = v.slag > .05 && v.kelvin >= BloomeryRules.SLAG_FREEZE_K;
        c.rect(206, 129, 24, 7, full ? mix(0x6a2a1c, 0xffa23c, Math.clamp(v.slag, 0, 1)) : 0x15111a);
        face(c, 226, 127, 9, 11, RAW, 2); // the clay plug
        c.poly(0x2b1f20, 234, 136, 262, 141, 262, 146, 232, 146);
        c.poly(0x5c4436, 235, 137, 261, 142, 261, 144, 234, 144);
        for (int i = 0; i < Math.min(4, v.taps); i++) { // so many runs of slag are still to come
            int x = 240 + i * 6;
            c.faded(.6, () -> c.oval(x, 141, 2, 1, 0xffb36a));
        }
        if (v.rake) {
            c.glow(222, 132, 18, 0xff9a3c, .5 + .3 * Math.sin(t * 5));
            c.line(262, 118, 238, 130, 0xffdc8a, 2);
            c.line(238, 130, 243, 124, 0xffdc8a, 2);
            c.line(238, 130, 245, 131, 0xffdc8a, 2);
        }
    }

    // ---- 照这样炼下去会得到什么

    public static final int PROMISE_X = 292, PROMISE_Y = 8, PROMISE_W = 40, PROMISE_H = 52;

    private static void promise(SceneCanvas c, View v) {
        panel(c, PROMISE_X, PROMISE_Y, PROMISE_W, PROMISE_H, TIMBER);
        c.rect(PROMISE_X + 4, PROMISE_Y + 10, PROMISE_W - 8, PROMISE_H - 16, 0x3c2620);
        int x = PROMISE_X + PROMISE_W / 2, y = PROMISE_Y + 30;
        c.oval(x, y + 12, 13, 2, 0x24171a);
        switch (v.will) {
            case NONE -> c.dotBox(x - 11, y - 9, 22, 19, 0x8a6d58);
            case WROUGHT -> bloom(c, x, y, 10, IRON, 0);
            case STEELY -> {
                bloom(c, x, y, 10, new int[] {0x1d2733, 0x42566a, 0x6f8ca2, 0xb3cfdd, 0xf2fbff}, 0);
                c.line(x - 1, y - 9, x - 1, y - 5, 0xf2fbff);
                c.line(x - 3, y - 7, x + 1, y - 7, 0xf2fbff);
            }
            case COLD -> { // a clinker of half-melted ore with cracks in it
                bloom(c, x, y, 10, SLAG5, 1);
                c.line(x - 8, y - 4, x - 2, y + 2, 0x150e10, 1);
                c.line(x - 2, y + 2, x - 4, y + 7, 0x150e10, 1);
                c.line(x + 2, y - 6, x + 6, y + 3, 0x150e10, 1);
            }
            case CAST_IRON -> { // it ran out as liquid: a puddle set flat
                c.oval(x, y + 6, 13, 4, IRON[0]);
                c.oval(x, y + 5, 12, 3, MOLTEN[2]);
                c.oval(x - 2, y + 4, 8, 2, MOLTEN[4]);
                c.rect(x - 1, y - 9, 3, 13, MOLTEN[3]);
                c.rect(x, y - 9, 1, 13, MOLTEN[4]);
            }
        }
    }

    private static final int[] SLAG5 = {0x2b1b1f, 0x4a3230, 0x76564a, 0x9c5a3a, 0xb98a68};

    private BloomeryScene() {}
}
