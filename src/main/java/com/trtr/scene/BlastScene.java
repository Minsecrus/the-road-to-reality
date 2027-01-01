package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BlastFurnaceRules.State;

/**
 * 高炉界面那幅画：剖开的炉身，料钟下面一批一批的料，越往下越热；风口以下是炉缸，渣浮在铁水上。左边是风，右边是渣丝和这一炉会出什么铁。
 * 只用 JDK，输入是一份 {@link View}。
 */
public final class BlastScene {
    public static final int SCALE_X = 268, SCALE_TOP = 10, SCALE_BOTTOM = 138;
    /** 炉子的中线；料柱从 TOP 到 BOSH，风口在 BOSH，炉缸从那里到 BED。 */
    public static final int MIDDLE = 164, TOP = 22, BOSH = 100, BED = 139;
    private static final int IRON_DEEP = 15, SLAG_DEEP = 18;
    private static final int[] RUST = {0x3d1713, 0x74291b, 0xa8452a, 0xd4744a}, LIME = {0x6f6459, 0xa89c8c, 0xd6ccb9, 0xf6efdd};
    private static final int[][] FIREBRICK = {{0x4a3a30, 0x9c7c5e, 0xcaa67e, 0xb08f6c}, {0x45352d, 0x8d6e53, 0xbb966f, 0xa07f60}, {0x4e3d32, 0xa78765, 0xd4b288, 0xbb9973}};

    /** 一批料：矿、焦、熔剂各有多少，按一层装满是 1 算；state 是它走到炉缸会怎样。 */
    public record Layer(double ore, double coke, double flux, State state) {
        double thick() {
            return ore + coke + flux;
        }
    }

    /**
     * @param ratio     风的大小，0 是没风；blastK 是风温
     * @param iron      炉缸里的铁水，1 是要淹风口；slag 是渣
     * @param basicity  现在这锅渣的碱度，没有渣是 NaN
     * @param warming   还在烘炉
     * @param flare     炉顶的煤气没接走，点着烧掉
     * @param ghost     拿着的料会码成的样子，没有是 null；onTop 是另起一批
     * @param pig       接下来出什么铁的含硅，NaN 是出不了
     * @param needs     铁水要的火色，reach 是上面这批料烧得到的
     */
    public record View(int height, boolean lit, boolean frozen, boolean warming, double hearthK, double ratio, double blastK, int tuyeres, boolean bell, boolean tapHole, boolean notch,
            List<Layer> layers, double iron, double slag, double basicity, boolean flare, boolean tapNow, boolean slagNow, Layer ghost, boolean onTop, double pig,
            double[] needs, double reach) {}

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        blower(c, t, v);
        shell(c, v);
        burden(c, t, v);
        hearth(c, t, v);
        ports(c, t, v);
        bell(c, t, v);
        fireScale(c, t, SCALE_X, SCALE_TOP, SCALE_BOTTOM, v.hearthK, v.reach, v.needs);
        pig(c, v);
        thread(c, t, v);
    }

    /** 炉膛在这个高度有半边多宽：上头窄，往下渐宽，到炉腹收回来。 */
    private static double half(double y) {
        return y <= 84 ? 24 + 14 * Math.clamp((y - TOP) / (84 - TOP), 0, 1) : y <= BOSH ? 38 - 8 * (y - 84) / (BOSH - 84) : 30;
    }

    private static void row(SceneCanvas c, double y, int rgb) {
        double h = half(y);
        c.rect(MIDDLE - h, y, h * 2, 1, rgb);
    }

    // ---- 炉壳

    private static void shell(SceneCanvas c, View v) {
        c.seed(318);
        for (int y = 14, course = 0; y < 146; y += 6, course++) {
            double h = Math.round(half(y + 3)) + 18, in = h - 17;
            c.rect(MIDDLE - h - 1, y, h * 2 + 2, 7, 0x3a2c26);
            for (int side = -1; side <= 1; side += 2) {
                double from = side < 0 ? MIDDLE - h : MIDDLE + in, cut = course % 2 == 0 ? 6 : 11;
                for (int part = 0; part < 2; part++) {
                    int[] p = FIREBRICK[c.random(0, 2)];
                    double x = part == 0 ? from : from + cut, w = part == 0 ? cut - 1 : 17 - cut;
                    c.rect(x, y, w, 5, p[1]);
                    c.rect(x, y, w, 1, p[2]);
                    c.rect(x + c.random(1, 4), y + 2, 2, 1, p[3]);
                }
            }
        }
        for (int y : new int[] {17, 44, 71, 108}) {
            double h = half(y) + 19;
            face(c, MIDDLE - h, y, 20, 5, IRON, 1);
            face(c, MIDDLE + h - 20, y, 20, 5, IRON, 1);
            pin(c, MIDDLE - h + 4, y + 2, IRON, 1);
            pin(c, MIDDLE + h - 5, y + 2, IRON, 1);
        }
        for (double y = TOP - 4; y < BED + 2; y++) row(c, y, 0x17131a);
        if (v.lit || v.hearthK > 900) {
            c.glow(MIDDLE, BOSH + 4, 70, orange(v.hearthK), v.lit ? .75 : .35);
        }
    }

    private static int orange(double kelvin) {
        return fire(Math.min(kelvin, 1330));
    }

    // ---- 料柱

    private static void burden(SceneCanvas c, double t, View v) {
        double unit = (double) (BOSH - TOP) / Math.max(1, v.height), y = BOSH;
        int index = 0;
        for (Layer layer : v.layers) {
            y = batch(c, v, layer, y, unit, index++);
        }
        if (v.ghost != null) {
            Layer top = v.onTop || v.layers.isEmpty() ? new Layer(0, 0, 0, State.IDLE) : v.layers.getLast();
            double from = y, high = Math.max(2, (v.ghost.thick() - top.thick()) * unit);
            int which = index;
            c.faded(.6 + .1 * Math.sin(t * 3), () -> batch(c, v, v.onTop ? v.ghost : new Layer(Math.max(0, v.ghost.ore - top.ore), Math.max(0, v.ghost.coke - top.coke),
                    Math.max(0, v.ghost.flux - top.flux), State.IDLE), from, unit, which));
            double h = half(from - high);
            c.dotBox(MIDDLE - h + 1, from - high, h * 2 - 3, high, HINT);
        }
    }

    /** 画一批料，返回它上沿的高度。先下的矿在底下，焦压在上面，熔剂是白的几块。 */
    private static double batch(SceneCanvas c, View v, Layer layer, double floor, double unit, int index) {
        double ore = layer.ore * unit, coke = layer.coke * unit, flux = layer.flux * unit, top = floor - ore - coke - flux;
        c.seed(2000 + index * 77);
        for (double y = floor - 1; y >= top - .5; y--) {
            double down = Math.clamp((y - TOP) / (BOSH - TOP), 0, 1), k = v.lit && !v.warming ? BlastFurnaceRules.TOP_K + (BlastFurnaceRules.BOSH_K - BlastFurnaceRules.TOP_K) * down
                    : v.lit ? 300 + 1100 * down * down : 300;
            boolean isOre = floor - y <= ore;
            double done = Math.clamp((k - 850) / 700, 0, 1);
            int[] own = COAL;
            if (isOre) {
                own = new int[4];
                for (int i = 0; i < 4; i++) own[i] = mix(RUST[i], IRON[i], done);
            }
            int[] p = hot(own, k - 120, isOre ? .6 : .72);
            double h = half(y);
            c.rect(MIDDLE - h, y, h * 2, 1, p[1]);
            for (double x = MIDDLE - h; x < MIDDLE + h; ) {
                int wide = c.random(2, 5);
                c.rect(x, y, Math.min(wide, MIDDLE + h - x), 1, c.pick(p[0], p[1], p[2], p[2], p[3]));
                x += wide + 1;
            }
        }
        int[] white = v.lit ? hot(LIME, 700 + 700 * Math.clamp((top - TOP) / (BOSH - TOP), 0, 1), .5) : LIME;
        for (int i = 0; i < Math.ceil(flux * 9); i++) {
            double h = half(top) - 4;
            c.rect(MIDDLE + c.random(-(int) h, (int) h), top + c.random(0, (int) Math.max(1, coke * .6)), c.random(2, 3), 2, white[c.random(2, 3)]);
        }
        if (layer.state == State.COLD || layer.state == State.FROZEN) { // this batch will go wrong when it gets down there
            int rgb = layer.state == State.COLD ? 0x8fc4e8 : 0xf4ecd8;
            double h = half((top + floor) / 2), high = Math.max(3, floor - top);
            for (int side = -1; side <= 1; side += 2) { // a clamp in from each wall, dark-edged so that it shows on glowing coke
                double x = side < 0 ? MIDDLE - h : MIDDLE + h - 3, arm = side < 0 ? x : x - 6;
                c.rect(arm - 1, top - 1, 11, 4, 0x15181d);
                c.rect(arm - 1, top + high - 3, 11, 4, 0x15181d);
                c.rect(x - 1, top, 5, high, 0x15181d);
                c.rect(x, top, 3, high, rgb);
                c.rect(arm, top, 9, 2, rgb);
                c.rect(arm, top + high - 2, 9, 2, rgb);
            }
        }
        return top;
    }

    // ---- 炉缸

    private static void hearth(SceneCanvas c, double t, View v) {
        double k = v.hearthK, iron = Math.clamp(v.iron, 0, 1.05) * IRON_DEEP, slag = Math.clamp(v.slag, 0, 1.05) * SLAG_DEEP;
        boolean runny = !v.frozen && k > BlastFurnaceRules.PIG_MELT_K - 40;
        for (double y = BOSH; y < BED; y++) row(c, y, mix(0x17131a, orange(k), Math.clamp((k - 900) / 1100, 0, .5)));
        if (v.lit && v.ratio > 0) for (int i = 0; i < 9; i++) { // coke dancing in front of the tuyeres
            double a = t * 9 + i * 2.1;
            c.rect(MIDDLE - 26 + (i % 2) * 44 + 4 * Math.sin(a), BOSH + 6 + 4 * Math.cos(a * 1.3), 3, 2, i % 3 == 0 ? 0xfff6c8 : 0xffb548);
        }
        int[] metal = runny ? MOLTEN : hot(IRON, k, .6);
        if (iron > .4) {
            c.rect(MIDDLE - 30, BED - iron, 60, iron, metal[2]);
            c.rect(MIDDLE - 30, BED - iron, 60, 2, metal[4]);
            for (int i = 0; runny && i < 5; i++) c.rect(MIDDLE - 26 + (i * 12 + t * 2) % 50, BED - iron + 4 + i * 3 % Math.max(1, iron - 4), 6, 1, metal[3]);
        }
        if (slag > .4) {
            int[] glass = glass(v.basicity), p = runny ? hot(glass, 1180, .55) : glass;
            double top = BED - iron - slag;
            c.rect(MIDDLE - 30, top, 60, slag, p[1]);
            c.rect(MIDDLE - 30, top, 60, 2, p[3]);
            c.seed(8);
            for (int i = 0; i < slag * 1.4; i++) c.rect(MIDDLE - 28 + c.random(0, 50), top + 2 + c.random(0, (int) Math.max(1, slag - 4)), c.random(2, 6), 1, c.pick(p[0], p[2]));
        }
        if (v.frozen) for (int i = 0; i < 7; i++) c.line(MIDDLE - 26 + i * 8, BED - iron - slag + 2, MIDDLE - 22 + i * 8 - i % 3 * 3, BED - 2, 0x0f1216);
        // the lip of the tuyeres: neither the iron nor the slag may come up to it
        boolean near = v.iron > .8 || v.slag > .8;
        c.dots(MIDDLE - 29, BED - IRON_DEEP - SLAG_DEEP, MIDDLE + 29, BED - IRON_DEEP - SLAG_DEEP, near ? 0xff8a5a : 0xb08462, near ? 3 : 5);
        c.rect(MIDDLE - 48, BED, 96, 7, 0x2f2320);
        for (int x = MIDDLE - 48; x < MIDDLE + 48; x += 24) brick(c, x, BED, 23, 7, FIREBRICK[x / 24 % 3]);
    }

    /** 渣的颜色：酸渣像墨绿的玻璃，碱渣像石头，居中的灰褐。 */
    private static int[] glass(double basicity) {
        return basicity < .8 ? new int[] {0x0f1c1a, 0x1e3a34, 0x356358, 0x6fa595} : basicity > 1.3 ? new int[] {0x5b554d, 0x8b8479, 0xb3ac9f, 0xd9d3c6} : SLAG;
    }

    // ---- 风

    /** 活塞鼓风机和进风的管；有热风时管子发红。 */
    private static void blower(SceneCanvas c, double t, View v) {
        boolean wind = v.ratio > 0;
        double beat = wind ? .5 + .5 * Math.sin(t * (1.5 + 3 * v.ratio)) : .2;
        Runnable all = () -> {
            face(c, 20, 132, 52, 9, TIMBER);
            band(c, 26, 82, 32, 50, IRON, true);
            face(c, 23, 78, 38, 6, IRON, 1);
            face(c, 23, 128, 38, 6, IRON, 1);
            c.rect(40, 52 + beat * 14, 4, 27 - beat * 14, IRON[3]);
            face(c, 34, 48 + beat * 14, 16, 6, BRASS, 1);
            c.line(42, 50 + beat * 14, 66, 40, IRON[1], 3);
            wheel(c, 72, 40, 12, TIMBER, wind ? t * (1 + 2 * v.ratio) : .4, 6);
            int[] pipe = hot(STEEL, v.blastK + 260, .7);
            band(c, 58, 98, 64, 10, pipe, false);
            face(c, 84, 96, 5, 14, IRON, 1);
            c.poly(IRON[0], 112, 96, 136, 100, 136, 107, 112, 110);
            c.poly(IRON[3], 113, 97, 135, 101, 135, 103, 113, 103);
        };
        if (v.tuyeres == 0) c.faded(.4, all); else all.run();
        if (wind) for (int i = 0; i < 3; i++) { // the wind goes by: the harder it blows, the faster
            double x = 62 + (t * 30 * v.ratio + i * 17) % 50;
            c.line(x, 101, x + 3, 103, 0xfff2c8);
            c.line(x, 105, x + 3, 103, 0xfff2c8);
        }
    }

    // ---- 出铁口、出渣口

    private static void ports(SceneCanvas c, double t, View v) {
        for (int side = -1; side <= 1; side += 2) {
            if (side < 0 && v.tuyeres < 1 || side > 0 && v.tuyeres < 2) continue;
            double x = MIDDLE + side * 32;
            c.oval(x, 103, 4, 4, IRON[0]);
            c.oval(x, 103, 3, 3, v.lit && v.ratio > 0 ? 0xfff0b0 : 0x3a2a28);
            if (v.lit && v.ratio > 0) c.glow(x - side * 6, 103, 15, 0xffd27a, .8 * v.ratio);
        }
        if (v.tapHole) {
            c.rect(MIDDLE - 50, 130, 21, 8, IRON[0]);
            c.rect(MIDDLE - 49, 132, 20, 5, v.iron > .02 && !v.frozen ? 0xff9d2a : 0x15111a);
            face(c, MIDDLE - 54, 130, 8, 9, RAW, 2);
            c.poly(0x3b2a20, MIDDLE - 54, 138, MIDDLE - 90, 143, MIDDLE - 90, 149, MIDDLE - 50, 149);
            c.poly(0x8a6844, MIDDLE - 55, 140, MIDDLE - 88, 144, MIDDLE - 88, 146, MIDDLE - 55, 145);
            if (v.tapNow) arrow(c, t, MIDDLE - 70, 122, MIDDLE - 56, 132);
        }
        if (v.notch) {
            c.rect(MIDDLE + 29, 119, 21, 7, IRON[0]);
            c.rect(MIDDLE + 29, 120, 20, 5, v.slag > .1 && !v.frozen ? 0xc4612c : 0x15111a);
            face(c, MIDDLE + 46, 118, 8, 9, RAW, 2);
            c.poly(0x332723, MIDDLE + 54, 126, MIDDLE + 88, 140, MIDDLE + 88, 147, MIDDLE + 54, 133);
            c.poly(0x6a5646, MIDDLE + 55, 128, MIDDLE + 87, 142, MIDDLE + 87, 144, MIDDLE + 55, 130);
            if (v.slagNow) arrow(c, t, MIDDLE + 74, 110, MIDDLE + 58, 121);
        }
    }

    private static void arrow(SceneCanvas c, double t, double x, double y, double u, double w) {
        c.glow(u, w, 16, 0xff9a3c, .5 + .3 * Math.sin(t * 5));
        c.line(x, y, u, w, 0xffdc8a, 2);
        double side = Math.signum(u - x);
        c.line(u, w, u - side * 7, w - 1, 0xffdc8a, 2);
        c.line(u, w, u - side, w - 7, 0xffdc8a, 2);
    }

    // ---- 料钟

    private static void bell(SceneCanvas c, double t, View v) {
        Runnable all = () -> {
            c.rect(MIDDLE - 1, 0, 3, 8, IRON[3]);
            c.poly(IRON[0], MIDDLE - 27, 6, MIDDLE + 27, 6, MIDDLE + 19, 15, MIDDLE - 19, 15);
            c.poly(IRON[2], MIDDLE - 25, 7, MIDDLE + 25, 7, MIDDLE + 18, 14, MIDDLE - 18, 14);
            c.rect(MIDDLE - 25, 7, 50, 1, IRON[4]);
            c.poly(IRON[0], MIDDLE - 3, 6, MIDDLE + 3, 6, MIDDLE + 15, 19, MIDDLE - 15, 19);
            c.poly(IRON[3], MIDDLE - 2, 7, MIDDLE + 2, 7, MIDDLE + 13, 18, MIDDLE - 13, 18);
            c.poly(IRON[4], MIDDLE - 2, 7, MIDDLE - 1, 7, MIDDLE - 5, 18, MIDDLE - 10, 18);
        };
        if (v.bell) all.run(); else {
            c.faded(.35, all);
            c.dotBox(MIDDLE - 27, 2, 54, 17, HINT);
        }
        if (!v.lit) return;
        if (v.flare) for (int i = 0; i < 9; i++) { // top gas burning off at the mouth: a waste, and it can be seen
            double high = 7 + 4 * Math.sin(t * 8 + i * 1.7);
            c.rect(MIDDLE - 30 + i * 7, 9 - high, 3, high, i % 3 == 0 ? 0x7f9ae0 : i % 3 == 1 ? 0xffb548 : 0xff7a2a);
        }
        else smoke(c, t, MIDDLE + 22, 6, false, 4);
    }

    // ---- 右边两块板：会出什么铁、渣丝

    public static final int PANEL_X = 292, PANEL_W = 40, PANEL_H = 50, PIG_Y = 8, THREAD_Y = 64;

    private static void pig(SceneCanvas c, View v) {
        panel(c, PANEL_X, PIG_Y, PANEL_W, PANEL_H, TIMBER);
        c.rect(PANEL_X + 4, PIG_Y + 10, PANEL_W - 8, PANEL_H - 16, 0x3c2620);
        int x = PANEL_X + 7, y = PIG_Y + 20;
        if (Double.isNaN(v.pig)) {
            c.dotBox(x + 1, y + 1, 24, 12, 0x8a6d58);
            return;
        }
        boolean grey = v.pig >= BlastFurnaceRules.GREY_SILICON;
        int[] p = grey ? new int[] {0x1b1e22, 0x3b4045, 0x5d646a, 0x858d91, 0xaab1b2} : new int[] {0x3a464e, 0x7d8c94, 0xaebcc2, 0xdbe6e8, 0xffffff};
        bar(c, x, y, 26, 12, p);
        c.seed(5);
        if (grey) for (int i = 0; i < 12; i++) c.rect(x + 4 + c.random(0, 16), y + 3 + c.random(0, 7), 1, 1, 0x16181b); // flakes of graphite
        else for (int i = 0; i < 4; i++) c.line(x + 5 + i * 5, y + 11, x + 7 + i * 5, y + 4, 0xf8ffff); // needles of cementite
    }

    /** 铁钎挑起一点渣：酸渣拉成长丝，碱渣断得短，冷了掉渣。 */
    private static void thread(SceneCanvas c, double t, View v) {
        panel(c, PANEL_X, THREAD_Y, PANEL_W, PANEL_H, TIMBER);
        c.rect(PANEL_X + 4, THREAD_Y + 10, PANEL_W - 8, PANEL_H - 16, 0x3c2620);
        int x = PANEL_X + 8, y = THREAD_Y + 15;
        c.line(x - 2, y - 3, x + 24, y, IRON[1], 3);
        c.line(x - 2, y - 3, x + 24, y - 1, IRON[3], 1);
        if (Double.isNaN(v.basicity)) return;
        int[] p = glass(v.basicity);
        c.oval(x + 21, y + 2, 4, 3, p[0]);
        c.oval(x + 21, y + 1, 3, 2, p[3]);
        if (v.basicity < .8) {
            for (int i = 0; i < 24; i++) c.rect(x + 21 - i * .35 + Math.sin(t * 1.5 + i * .25) * .8, y + 4 + i, 1, 1, i % 5 == 0 ? p[3] : p[2]);
        } else if (v.basicity <= 1.3) {
            for (int i = 0; i < 11; i++) c.rect(x + 21, y + 4 + i, i < 6 ? 2 : 1, 1, p[2]);
            c.oval(x + 21, y + 24, 2, 2, p[3]);
        } else {
            c.rect(x + 20, y + 5, 3, 3, p[2]);
            c.seed(31);
            for (int i = 0; i < 14; i++) c.rect(x + 12 + c.random(0, 14), y + 21 + c.random(0, 4), c.random(1, 2), 1, c.pick(p[1], p[2], p[3]));
        }
    }

    private BlastScene() {}
}
