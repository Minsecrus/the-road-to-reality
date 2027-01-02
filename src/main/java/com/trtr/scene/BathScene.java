package com.trtr.scene;

import static com.trtr.scene.Pal.*;
import static com.trtr.scene.SceneArt.*;

import java.util.List;

import com.trtr.process.Refining.SlagColour;
import com.trtr.process.SteelCasting.Strand;
import com.trtr.process.SteelTrial.Stage;

/**
 * 炼钢的四种炉子共用的一幅画。左边是剖开的炉子和里头那池钢：冒泡多凶看碳，浮着的一层是渣，颜色是热度。底下一条是照这样炼下去的样子：
 * 上面那道线是碳，越走越低；下面那道是钢水比凝固点高出多少，矮了就要凝。拖着竖线挑什么时候出钢，右边马上画出那时倒出来会怎样：
 * 钢包里装多满、多久凝住、连铸机来不来得及拉完，和那时的钢弯不弯得动。只用 JDK，输入是一份 {@link View}。
 */
public final class BathScene {
    public enum Kind { PUDDLING, CONVERTER, OPEN_HEARTH, ARC }

    /** 试算曲线上的一点。over 是钢水高出凝固点几度，负的是凝着。 */
    public record Point(double carbon, double over, Stage stage, boolean pours, Refined refined) {
        public Point(double carbon, double over, Stage stage, boolean pours) {
            this(carbon, over, stage, pours, null);
        }
    }

    /** 电弧炉精炼时另外要看的：渣的颜色，钢里的磷、硫（重量 %）和各自到多少就看得出脆，会烧掉的合金还有几成在钢里（没有合金是 NaN）。 */
    public record Refined(SlagColour slag, double phosphorus, double coldShort, double sulfur, double hotShort, double kept) {}

    /** 炉子里此刻的样子。fill 是装到几成，slag 是渣层有多厚（0～1），solid 是里头还有几成没化；colour 是渣的颜色，看不出颜色的炉子是 null。 */
    public record Pool(Stage stage, double kelvin, double carbon, double fill, double slag, double solid, SlagColour colour) {
        public Pool(Stage stage, double kelvin, double carbon, double fill, double slag, double solid) {
            this(stage, kelvin, carbon, fill, slag, solid, null);
        }
    }

    /**
     * 炉子外头的。
     *
     * @param lit       火着着（转炉是正吹着，电弧炉是弧打着）
     * @param working   有人在搅
     * @param fuel      炉排上几件燃料，missing 是还缺几件
     * @param stoves    平炉的蓄热室有几座
     * @param electrode 电弧炉的电极还剩几根，可以是小数
     * @param setK      电弧炉设定的温度；on 是合着闸
     * @param lining    转炉炉衬还剩几成
     * @param lagged    电弧炉外壁贴着保温砖的有几成
     * @param lance     氧枪正往池子里吹，吹的气里氧占几成；没在吹是 0
     */
    public record Rig(boolean lit, boolean working, int fuel, int missing, int stoves, double electrode, double setK, boolean on, double lining, double lagged, double lance) {
        public Rig(boolean lit, boolean working, int fuel, int missing, int stoves, double electrode, double setK, boolean on, double lining, double lagged) {
            this(lit, working, fuel, missing, stoves, electrode, setK, on, lining, lagged, 0);
        }
    }

    /**
     * 挑定的那一刻倒出来会怎样。
     *
     * @param ladle   出钢口接着钢包
     * @param fill    钢包装到几成；stuck 是其中几成会凝在包里拉不出来
     * @param kelvin  包里的钢几度
     * @param runs    多少秒以后凝住
     * @param casts   连铸机几秒拉完，没有连铸机是 −1
     * @param guides  几段夹辊；strand 是坯壳兜不兜得住
     * @param bars    不连铸，浇成几根，heads 是其中几根空头
     * @param bend    那时的钢弯到几成不断：1 是对折，0 是一敲就断
     * @param torn    弯的地方撕开了：硫多热脆，或者吹过了头
     * @param balls   搅炼炉：收得出几团铁；别的炉子是 0
     */
    public record Poured(boolean ladle, double fill, double stuck, double kelvin, int runs, int casts, int guides, Strand strand, int bars, int heads, double bend, boolean torn, int balls) {}

    /** cursor 是挑定的那一点，没得挑是 −1；due 是挑定的时候到了。 */
    public record View(Kind kind, Pool pool, Rig rig, List<Point> curve, int cursor, boolean due, Poured poured) {}

    // ---- 哪里是什么

    /** 炉子、去处、曲线三块。 */
    public static final int LEFT = 12, FLOOR = 102, DEST_X = 224, DEST_W = 108, CHART_X = 12, CHART_Y = 106, CHART_W = 320, CHART_H = 42;
    public static final int LANE_X = CHART_X + 6, LANE_W = CHART_W - 12;
    private static final int CARBON_Y = CHART_Y + 5, CARBON_H = 17, STAGE_Y = CARBON_Y + CARBON_H + 1, HEAT_Y = STAGE_Y + 4, HEAT_H = 10;
    /** 电弧炉的温度推子。 */
    public static final int DIAL_X = 20, DIAL_TOP = 14, DIAL_BOTTOM = 74, LEVER_X = 14, LEVER_Y = 80;

    /** 料从哪里装、池子在哪里，[x, y, w, h]。 */
    public static int[] pool(Kind kind) {
        return switch (kind) {
            case CONVERTER -> new int[] {68, 30, 84, 68};
            case ARC -> new int[] {66, 44, 110, 52};
            default -> new int[] {78, 46, 92, 36};
        };
    }

    /** 炉排。 */
    public static int[] grate() {
        return new int[] {20, 48, 46, 50};
    }

    /** 出钢口。 */
    public static int[] tap(Kind kind) {
        return switch (kind) {
            case CONVERTER -> new int[] {154, 26, 48, 56};
            case ARC -> new int[] {176, 66, 40, 34};
            default -> new int[] {112, 82, 46, 20};
        };
    }

    /** 画面里的横坐标落在曲线的第几点。 */
    public static int pointAt(double x, int points) {
        return points <= 1 ? 0 : (int) Math.clamp(Math.round((x - LANE_X) / LANE_W * (points - 1)), 0, points - 1);
    }

    public static double pointX(int index, int points) {
        return LANE_X + (points <= 1 ? 0 : (double) LANE_W * index / (points - 1));
    }

    // ---- 画

    public static void paint(SceneCanvas c, double t, View v) {
        c.push();
        c.translate(-8, 0);
        workshop(c);
        c.pop();
        switch (v.kind) {
            case CONVERTER -> converter(c, t, v);
            case ARC -> arc(c, t, v);
            default -> reverberatory(c, t, v);
        }
        destination(c, t, v);
        chart(c, t, v);
    }

    /** 钢水的颜色：越热越白。比火色标尺暗一截，不然满池一片白，看不见泡。 */
    private static int steel(double kelvin) {
        return kelvin <= 1400 ? fire(kelvin - 60) : mix(fire(1340), 0xfff2c0, Math.min(1, (kelvin - 1400) / 600));
    }

    /** 一行里多边形从哪到哪；它得是凸的。 */
    private static double[] span(double[] p, double y) {
        double low = Double.MAX_VALUE, high = -Double.MAX_VALUE;
        for (int i = 0; i < p.length; i += 2) {
            int j = (i + 2) % p.length;
            double a = p[i + 1], b = p[j + 1];
            if (Math.min(a, b) > y || Math.max(a, b) < y || a == b) continue;
            double x = p[i] + (y - a) * (p[j] - p[i]) / (b - a);
            low = Math.min(low, x);
            high = Math.max(high, x);
        }
        return low > high ? null : new double[] {low, high};
    }

    /** 一圈炉壁：里头那个洞先画好，再从外到里把边补上，洞里的东西就切成了洞的形状。 */
    private static void ring(SceneCanvas c, double[] outer, double[] inner, int rgb) {
        for (int y = 0; y < 150; y++) {
            double[] out = span(outer, y + .5), in = span(inner, y + .5);
            if (out == null) continue;
            if (in == null) {
                c.rect(out[0], y, out[1] - out[0], 1, rgb);
            } else {
                c.rect(out[0], y, in[0] - out[0], 1, rgb);
                c.rect(in[1], y, out[1] - in[1], 1, rgb);
            }
        }
    }

    // ---- 池子：四种炉子一个画法

    /** 黑、褐、绿、灰、白五种渣，和 {@link SlagColour} 一个顺序。 */
    private static final int[][] CRUST = {{0x08080c, 0x16161c, 0x26262e, 0x555560}, {0x3a2212, 0x5e3a1f, 0x84552e, 0xb07a48}, {0x1c3a22, 0x2f5a34, 0x4a8450, 0x7ab882},
            {0x44444a, 0x6a6a70, 0x92929a, 0xc0c0c8}, {0xa8a49a, 0xd0ccc0, 0xf2eee2, 0xffffff}};

    /** 一池料，画在已经裁好的洞里；floor 是池底，deep 是装满时多深。 */
    private static void pool(SceneCanvas c, double t, Pool pool, double x, double floor, double w, double deep, boolean fizzing) {
        if (pool.stage == Stage.EMPTY || pool.fill <= 0) return;
        double high = Math.max(5, deep * Math.min(1, pool.fill)), top = floor - high, slag = Math.min(high * .45, 1.5 + (pool.colour == null ? 7 : 13) * pool.slag) * (pool.slag > .005 ? 1 : 0);
        int body = steel(pool.kelvin);
        if (pool.stage == Stage.SOLID || pool.stage == Stage.FROZEN) {
            boolean set = pool.stage == Stage.FROZEN;
            int[] p = hot(IRON, pool.kelvin - 150, set ? .3 : .8);
            c.rect(x, set ? top : floor - high * (1 - pool.solid) * .8, w, high, set ? p[1] : body);
            c.seed(17);
            int rows = Math.max(1, (int) Math.round(high / 7));
            for (int row = 0; row < rows; row++) {
                for (int i = 0; i * 17 < w - 10; i++) bar(c, x + 3 + i * 17 + row % 2 * 7, floor - 7 - row * 7 + c.random(0, 1), 16, 6, p);
            }
            if (set) for (int i = 0; i < w / 9; i++) c.line(x + 4 + i * 9, top + c.random(1, 4), x + 8 + i * 9, top + c.random(6, 11), p[0]);
            return;
        }
        c.rect(x, top, w, high, body);
        c.rect(x, top + slag, w, Math.min(2, high), mix(body, 0xffffff, .5));
        for (int i = 0; i < 7; i++) { // currents in the metal
            double drift = (t * 5 + i * 23) % w, y = top + slag + 4 + i * 5 % Math.max(3, high - slag - 4);
            if (y < floor - 1) c.rect(x + drift, y, Math.min(9, x + w - x - drift), 1, mix(body, 0xff9a2a, .35));
        }
        // carbon burning in the bath is what makes it boil
        double boil = Math.clamp(pool.carbon / 2.2, 0, 1) * (fizzing ? 1 : .55);
        int bubbles = (int) Math.round(3 + 15 * boil);
        for (int i = 0; pool.carbon > .09 && i < bubbles; i++) {
            double rise = (t * (.5 + boil) + i * .37) % 1, u = x + 4 + (i * 31 + 7) % Math.max(1, (int) w - 8), r = 1 + 2.4 * boil * (i % 3 + 1) / 3 * (.4 + rise * .6);
            c.oval(u, floor - 2 - (high - slag - 2) * rise, r, r, mix(body, 0xffffff, .55));
        }
        if (slag > 0) {
            int[] p = pool.colour == null || pool.colour == SlagColour.NONE ? hot(SLAG, Math.min(1420, pool.kelvin - 320), .72) : hot(CRUST[pool.colour.ordinal() - 1], Math.min(1420, pool.kelvin - 320), .22);
            c.rect(x, top, w, slag, p[2]);
            c.rect(x, top, w, 1, p[3]);
            c.seed(5);
            for (int i = 0; i < w / 6; i++) c.rect(x + c.random(0, (int) w - 4), top + c.random(0, Math.max(0, (int) slag - 1)), c.random(2, 5), 1, p[c.random(1, 3)]);
            for (int i = 0; i < 2 + 9 * boil && pool.carbon > .09; i++) { // where the gas breaks through: a white eye, a blue candle on it
                double u = x + 5 + (i * 41 + 13) % Math.max(1, (int) w - 10), pulse = .5 + .5 * Math.sin(t * 6 + i * 1.9);
                c.rect(u - 2, top, 4, Math.max(1, slag - 1), mix(body, 0xffffff, .5));
                if (pulse > .35) {
                    c.rect(u - 1, top - 2 - 4 * pulse * boil, 2, 2 + 4 * pulse * boil, 0x7fa4ff);
                    c.rect(u - 1, top - 1, 2, 1, 0xfff3c8);
                }
            }
        }
        c.glow(x + w / 2, top, w * .7, fire(Math.min(1450, pool.kelvin)), pool.colour == SlagColour.BLACK ? .08 : .3);
    }

    // ---- 搅炼炉、平炉：火从左边的炉排翻过火桥，贴着池子烧过去，从右边的烟道走

    private static final int[][] REFRACTORY = {{0x5f4a3c, 0xb08d6b, 0xd6b68e, 0xc19d78}, {0x5a4538, 0xa68263, 0xcbaa83, 0xb69270}, {0x67503f, 0xb9966f, 0xdfc298, 0xc9a67e}};

    private static void reverberatory(SceneCanvas c, double t, View v) {
        boolean big = v.kind == Kind.OPEN_HEARTH;
        c.seed(29);
        c.rect(12, 30, 206, 73, 0x3b2a24);
        for (int row = 0; row < 7; row++) for (int x = 13 - row % 2 * 12; x < 217; x += 24) {
            int left = Math.max(13, x), right = Math.min(217, x + 23);
            if (right - left > 3) brick(c, left, 92 - row * 10, right - left, 10, c.pick(REFRACTORY));
        }
        // the flue on the right and the stack it goes to
        c.rect(186, 0, 30, 40, 0x3b2422);
        for (int row = 0; row < 4; row++) for (int k = 0; k < 2; k++) brick(c, 187 + k * 14, row * 10 - 2, 14, 10, BRICKS[(row + k) % 4]);
        c.rect(195, 0, 12, 46, 0x1a1316);
        c.rect(168, 44, 38, 14, 0x1f1619);
        // the vault: the roof dips from the fire bridge to the flue and throws the flame down
        c.poly(0x1f1619, 22, 50, 40, 41, 70, 38, 128, 40, 172, 46, 172, 60, 22, 62);
        c.rect(22, 50, 42, 40, 0x1f1619);
        c.rect(78, 50, 92, 32, 0x1f1619);
        double k = v.pool.kelvin, warm = Math.clamp((k - 800) / 800, 0, 1);
        if (warm > 0) {
            c.faded(.5 * warm, () -> c.poly(fire(Math.min(k, 1500)), 24, 50, 40, 43, 70, 40, 128, 42, 170, 47, 170, 60, 24, 61));
            c.glow(96, 52, 84, fire(Math.min(k, 1450)), .55 * warm);
        }
        c.push();
        c.clip(78, 40, 92, 43);
        pool(c, t, v.pool, 78, 82, 92, big ? 26 : 18, v.rig.working || big);
        c.pop();
        // hearth plates and the bridge between the fire and the iron
        brick(c, 64, 58, 14, 32, REFRACTORY[1]);
        brick(c, 170, 62, 12, 28, REFRACTORY[2]);
        c.rect(76, 82, 96, 3, 0x2a2124);
        firebox(c, t, v);
        if (v.rig.lit) { // the flame over the bridge, drawn along the roof
            for (int i = 0; i < 22; i++) {
                double u = (t * 34 + i * 7.3) % 118, x = 58 + u, y = 47 + 2.5 * Math.sin(u * .09 + i) + (u > 70 ? (u - 70) * .1 : 0), fade = 1 - u / 130;
                int rgb = i % 3 == 0 ? 0xfff0b0 : i % 3 == 1 ? 0xffb240 : 0xff7a24;
                c.faded(.75 * fade, () -> c.rect(x, y, 9, 3, rgb));
            }
            smoke(c, t, 201, 6, false, 4);
        }
        if (big) {
            stove(c, t, 24, v.rig.stoves > 0, v.rig.lit);
            stove(c, t, 176, v.rig.stoves > 1, v.rig.lit);
        } else {
            rabble(c, t, v);
        }
        door(c, t, v);
    }

    private static void firebox(SceneCanvas c, double t, View v) {
        c.push();
        c.clip(22, 44, 42, 48);
        c.rect(22, 84, 42, 8, 0x120d10);
        if (v.rig.lit) {
            c.push();
            c.translate(43 - 180 * .62, 84 - 138 * .8);
            c.scale(.62, .8);
            fire(c, t, true);
            c.pop();
        }
        c.seed(77);
        int lumps = Math.min(12, v.rig.fuel);
        for (int i = 0; i < lumps; i++) rock(c, 27 + i % 6 * 7, 81 - i / 6 * 6, 4, v.rig.lit ? new int[] {0x321622, 0x632324, 0xc03919, 0xffab29} : COAL);
        for (int i = lumps; i < Math.min(12, lumps + v.rig.missing); i++) {
            int at = i;
            c.faded(.5 + .1 * Math.sin(t * 3), () -> rock(c, 27 + at % 6 * 7, 81 - at / 6 * 6, 4, COAL_GHOST));
            c.dotBox(22 + i % 6 * 7, 76 - i / 6 * 6, 8, 8, HINT);
        }
        c.pop();
        for (int x = 23; x < 62; x += 6) c.rect(x, 86, 4, 2, 0x586970);
    }

    /** 平炉两头的蓄热室：砌着格子砖；没有就画虚框。 */
    private static void stove(SceneCanvas c, double t, int x, boolean there, boolean hot) {
        if (!there) {
            c.rect(x, 90, 34, 12, 0x2a1f1d);
            c.dotBox(x, 90, 33, 12, HINT);
            return;
        }
        c.rect(x, 90, 34, 12, 0x2a1f1d);
        for (int row = 0; row < 3; row++) for (int i = 0; i < 6; i++) c.rect(x + 2 + i * 5 + row % 2 * 2, 92 + row * 3, 3, 2, hot ? mix(0xa85b3a, 0xff9a3c, .5 + .4 * Math.sin(t * .8 + (x > 100 ? 3 : 0))) : 0xa85b3a);
    }

    /** 搅棒从炉门伸进池子里搅。 */
    private static void rabble(SceneCanvas c, double t, View v) {
        double swing = v.rig.working ? Math.sin(t * 4) : 0, x = 128 + 16 * swing, y = 76;
        if (!v.rig.working) c.faded(.55, () -> stick(c, x, y));
        else stick(c, x, y);
    }

    private static void stick(SceneCanvas c, double x, double y) {
        c.line(154, 104, x, y, 0x172029, 4);
        c.line(154, 104, x, y, 0x93a5a5, 2);
        c.line(x - 6, y - 2, x + 1, y, 0x172029, 4);
        c.line(x - 6, y - 2, x + 1, y, 0xffb060, 2);
    }

    /** 炉门，也是出钢口。 */
    private static void door(SceneCanvas c, double t, View v) {
        int[] at = tap(v.kind);
        face(c, at[0], at[1] + 2, at[2], at[3] - 2, IRON, 2);
        c.rect(at[0] + 8, at[1] + 6, at[2] - 16, 7, mix(0x1a1216, steel(v.pool.kelvin), Math.clamp((v.pool.kelvin - 900) / 700, 0, .9)));
        pin(c, at[0] + 4, at[1] + 10, BRASS, 1);
        pin(c, at[0] + at[2] - 5, at[1] + 10, BRASS, 1);
        if (v.due) c.glow(at[0] + at[2] / 2.0, at[1] + 9, 22, 0xffd06a, .6 + .3 * Math.sin(t * 6));
    }

    // ---- 转炉：梨形的壳，底下进风，火从口里喷出来，火焰长什么样就是炼到哪一步

    private static void converter(SceneCanvas c, double t, View v) {
        Stage stage = v.pool.stage;
        boolean blowing = v.rig.lit && stage != Stage.EMPTY && stage != Stage.FROZEN;
        c.push();
        c.translate(110, 102);
        c.scale(1, .84); // leave the flame room over the mouth
        c.translate(-110, -102);
        if (blowing) flame(c, t, stage);
        // standards and trunnions
        for (int x : new int[] {40, 168}) {
            c.poly(0x172029, x - 8, 102, x - 3, 56, x + 5, 56, x + 10, 102);
            c.poly(0x586970, x - 6, 102, x - 2, 58, x + 4, 58, x + 8, 102);
            c.poly(0x93a5a5, x - 6, 102, x - 2, 58, x, 58, x - 2, 102);
        }
        band(c, 36, 58, 140, 8, IRON, false);
        // what is in it first, then the lining, as thick as what is left of it, and the shell around both
        double thick = 1.5 + 5.5 * v.rig.lining;
        double[] shell = {92, 16, 128, 16, 134, 26, 152, 40, 154, 74, 142, 96, 78, 96, 66, 74, 68, 40, 86, 26};
        double[] bare = {95, 15, 125, 15, 131, 28, 148, 42, 150, 73, 139, 92, 81, 92, 70, 73, 72, 42, 89, 28}, hollow = shrunk(bare, thick);
        c.poly(0x1a1216, hollow);
        c.push();
        c.clip(70, 14, 80, 80);
        double floor = 92 - thick;
        pool(c, t, v.pool, 70, floor, 80, 44, blowing);
        if (v.pool.solid > .01 && stage != Stage.SOLID && stage != Stage.FROZEN) { // cold pig swimming in the iron
            double top = floor - Math.max(5, 44 * v.pool.fill);
            for (int i = 0; i < Math.ceil(5 * v.pool.solid); i++) SceneArt.bar(c, 84 + i * 11, top - 2 + 2 * Math.sin(t * 2 + i), 14, 5, hot(IRON, 1000, .6));
        }
        c.pop();
        ring(c, shell, hollow, v.rig.lining < .25 ? 0xd06a48 : 0xc9a67e);
        ring(c, shell, bare, 0x46545c);
        ring(c, grown(shell, 1.6), shell, 0x172029);
        c.poly(0x93a5a5, 88, 27, 90, 27, 72, 41, 70, 72, 68, 72, 70, 40);
        // the wind box and its pipe
        face(c, 88, 96, 44, 7, IRON, 2);
        c.rect(14, 97, 76, 5, 0x172029);
        band(c, 14, 97, 76, 4, STEEL, false);
        for (int i = 0; i < 5; i++) c.rect(94 + i * 8, floor, 2, 97 - floor, 0x172029);
        if (blowing) {
            double deep = Math.max(5, 44 * v.pool.fill);
            for (int i = 0; i < 15; i++) {
                double rise = (t * 2.4 + i * .23) % 1, x = 95 + i % 5 * 8 + 2 * Math.sin(i + t * 9);
                c.faded(1 - rise * .6, () -> c.oval(x, floor - 2 - rise * (deep - 4), 1.5 + rise * 2, 1.5 + rise * 2, 0xfff8df));
            }
            for (int i = 0; i < 6; i++) c.rect(16 + (t * 60 + i * 13) % 74, 98, 5, 1, 0xabc4ac);
        } else if (stage != Stage.EMPTY && stage != Stage.FROZEN) {
            c.glow(110, 20, 26, steel(v.pool.kelvin), .35);
        }
        int rgb = v.due ? 0xffd06a : 0xb7a68f; // the way it tips
        for (int i = 0; i < 20; i++) {
            double a = -1.25 + i * .085;
            if (v.due || i % 2 == 0) c.rect(132 + Math.cos(a) * 46, 62 + Math.sin(a) * 46, 2, 2, rgb);
        }
        double tipX = 132 + Math.cos(.4) * 46, tipY = 62 + Math.sin(.4) * 46;
        c.poly(rgb, tipX - 5, tipY - 2, tipX + 6, tipY - 4, tipX + 1, tipY + 7);
        if (v.due) c.glow(176, 44, 26, 0xffd06a, .5 + .3 * Math.sin(t * 6));
        c.pop();
    }

    private static double[] grown(double[] p, double by) {
        return grownFrom(p, 110, 58, by);
    }

    /** 往中心收 by 这么多。 */
    private static double[] shrunk(double[] p, double by) {
        return grownFrom(p, 110, 58, -by);
    }

    private static double[] grownFrom(double[] p, double cx, double cy, double by) {
        double[] out = new double[p.length];
        for (int i = 0; i < p.length; i += 2) {
            double dx = p[i] - cx, dy = p[i + 1] - cy, n = Math.max(1, Math.hypot(dx, dy));
            out[i] = p[i] + dx / n * by;
            out[i + 1] = p[i + 1] + dy / n * by;
        }
        return out;
    }

    private static void flame(SceneCanvas c, double t, Stage stage) {
        if (stage == Stage.OVERBLOWN) { // brown smoke: that is iron going up
            for (int i = 0; i < 16; i++) {
                double z = (t * 16 + i * 3.1) % 40, x = 110 + z * .5 + 3 * Math.sin(t + i);
                int rgb = i % 3 == 0 ? 0xa0562c : 0x7c4326;
                c.faded((1 - z / 44) * .8, () -> c.oval(x, 16 - z * .7, 4 + z * .24, 3 + z * .18, rgb));
            }
            return;
        }
        double reach = switch (stage) {
            case SILICON, SOLID -> 15;
            case CARBON -> 40;
            case AFTERBLOW -> 20;
            default -> 5;
        };
        int low = stage == Stage.CARBON ? 0xfffbe6 : stage == Stage.DONE ? 0xffc35a : 0xff8a2c, high = stage == Stage.CARBON ? 0xffe28a : 0xc23a18;
        c.glow(110, 10, 20 + reach * 1.3, stage == Stage.CARBON ? 0xffe8a0 : 0xff6a1c, .55);
        for (int i = 0; i < 9; i++) {
            double x = 96 + i * 3.5, top = reach * (1 - Math.abs(i - 4) * .13) * (.85 + .15 * Math.sin(t * 9 + i * 1.7));
            for (int k = 0; k < top; k += 2) {
                double share = k / Math.max(1, top);
                c.rect(x + 2 * Math.sin(k * .25 - t * 8 + i) * share * 2 - 2 * (1 - share), 20 - k, 5 * (1 - share) + 1, 3, mix(low, high, share));
            }
        }
        int sparks = stage == Stage.SILICON ? 22 : stage == Stage.CARBON ? 8 : 3;
        for (int i = 0; i < sparks; i++) {
            double z = (t * 30 + i * 9) % 44, side = (i * 37 % 21 - 10) * .16;
            c.rect(110 + side * z * 1.5, 18 - z + z * z * .012, 1, 2, i % 2 == 0 ? 0xffe9a0 : 0xff9a3c);
        }
        if (stage == Stage.AFTERBLOW) smoke(c, t, 112, 8, true, 7);
    }

    // ---- 电弧炉：三根电极从炉盖插进来，弧打在料上；左边推温度、合闸

    public static double dialY(double kelvin) {
        return DIAL_BOTTOM - Math.clamp((kelvin - LOW_K) / (HIGH_K - LOW_K), 0, 1) * (DIAL_BOTTOM - DIAL_TOP);
    }

    public static double dialK(double y) {
        return LOW_K + Math.clamp((DIAL_BOTTOM - y) / (DIAL_BOTTOM - DIAL_TOP), 0, 1) * (HIGH_K - LOW_K);
    }

    /** 推子两头：和 {@code ElectricHeat} 的最低、最高设定一样。 */
    private static final double LOW_K = com.trtr.process.ElectricHeat.ARC_MIN_K, HIGH_K = com.trtr.process.ElectricHeat.ARC_K;

    private static void arc(SceneCanvas c, double t, View v) {
        boolean live = v.rig.lit;
        // the shell: a steel bowl, magnesite inside, a brick roof on it
        c.oval(121, 98, 62, 6, 0x24181a);
        double[] shell = {56, 47, 186, 47, 184, 77, 167, 98, 75, 98, 58, 77}, bare = {61, 46, 181, 46, 179, 75, 164, 94, 78, 94, 63, 75}, hollow = {68, 46, 174, 46, 172, 72, 159, 88, 83, 88, 70, 72};
        lagging(c, shell, (int) Math.round(6 * v.rig.lagged));
        c.poly(0x1a1216, hollow);
        double warm = Math.clamp((v.pool.kelvin - 800) / 900, 0, 1);
        if (warm > 0) c.glow(121, 72, 66, fire(Math.min(1450, v.pool.kelvin)), .5 * warm);
        c.push();
        c.clip(66, 48, 110, 41);
        pool(c, t, v.pool, 68, 88, 106, 33, live);
        c.pop();
        ring(c, shell, hollow, 0xb9a184);
        ring(c, shell, bare, 0x46545c);
        ring(c, grownFrom(shell, 121, 70, 1.6), shell, 0x172029);
        c.poly(0x93a5a5, 58, 48, 61, 48, 62, 75, 78, 95, 75, 96, 60, 77);
        c.poly(0x3b2422, 58, 47, 66, 36, 176, 36, 184, 47);
        for (int i = 0; i < 7; i++) brick(c, 62 + i * 17, 37, 16, 10, BRICKS[i % 4]);
        double top = 88 - Math.max(5, 33 * Math.min(1, v.pool.fill));
        int whole = (int) Math.ceil(v.rig.electrode - 1e-6);
        for (int i = 0; i < 3; i++) {
            double x = 91 + i * 26, high = i < whole ? Math.min(1, v.rig.electrode - i) : 0;
            if (high <= 0) {
                c.dotBox(x, 8, 9, 40, HINT);
                continue;
            }
            double tip = v.pool.stage == Stage.EMPTY ? 64 : Math.min(76, top - 5), up = tip - 20 - 38 * high;
            band(c, x, up, 9, tip - up, hot(COAL5, live ? 1300 : v.pool.kelvin - 300, .3), true);
            if (live) {
                c.rect(x + 1, tip - 4, 7, 4, 0xffe9c0);
                for (int k = 0; k < 2; k++) { // the arc jumps about
                    double a = x + 4, b = tip, land = top + 1;
                    while (b < land) {
                        double nextA = a + 4 * Math.sin(t * 47 + b * 1.7 + k * 2 + i), nextB = b + 2.5;
                        c.line(a, b, nextA, nextB, k == 0 ? 0xffffff : 0xb9c8ff);
                        a = nextA;
                        b = nextB;
                    }
                }
                c.glow(x + 4, tip + 3, 22, 0xcfd8ff, .55 + .25 * Math.sin(t * 31 + i * 2));
            }
        }
        if (v.rig.lance > 0) lance(c, t, v, top);
        // the spout
        c.poly(0x172029, 180, 68, 212, 76, 212, 84, 178, 82);
        c.poly(0x93a5a5, 180, 70, 210, 77, 210, 82, 179, 80);
        c.rect(184, 73, 24, 3, v.due ? 0xffd06a : 0x35414a);
        if (v.due) c.glow(198, 78, 24, 0xffd06a, .5 + .3 * Math.sin(t * 6));
        dial(c, v);
    }

    /** 氧枪从炉盖斜插进池子里。掺了氩的，冒的泡里有紫的。 */
    private static void lance(SceneCanvas c, double t, View v, double top) {
        double x = 158, y = Math.min(84, top + 9);
        c.line(174, 2, x, y, 0x172029, 5);
        c.line(174, 2, x, y, 0x93a5a5, 3);
        c.line(173, 2, x - 1, y, 0xdfe8e4, 1);
        for (int i = 0; i < 12; i++) {
            double rise = (t * 2 + i * .29) % 1, u = x - 3 + 12 * Math.sin(i * 2.3) * rise;
            int rgb = i % 4 + 1 > 4 * v.rig.lance + .5 ? 0xb58cff : 0xfff8df;
            c.faded(1 - rise * .5, () -> c.oval(u, y - rise * (y - top), 1.5 + rise * 2, 1.5 + rise * 2, rgb));
        }
        for (int i = 0; i < 8; i++) { // it spits
            double z = (t * 24 + i * 5) % 20, side = (i * 29 % 15 - 7) * .14;
            c.rect(x + side * z, top - z + z * z * .05, 1, 2, i % 2 == 0 ? 0xffe9a0 : 0xff9a3c);
        }
        c.glow(x, top, 20, 0xffd890, .6);
    }

    /** 贴在外壁上的保温砖，贴了几面画几面：两侧、底、顶。 */
    private static void lagging(SceneCanvas c, double[] shell, int faces) {
        int[][] parts = {{40, 48, 81, 32}, {121, 48, 82, 32}, {40, 80, 81, 30}, {121, 80, 82, 30}, {54, 28, 67, 9}, {121, 28, 67, 9}};
        for (int i = 0; i < Math.min(faces, parts.length); i++) {
            int[] at = parts[i];
            c.push();
            c.clip(at[0], at[1], at[2], at[3]);
            if (i < 4) {
                ring(c, grownFrom(shell, 121, 70, 9), shell, 0xe6d6b4);
                ring(c, grownFrom(shell, 121, 70, 9), grownFrom(shell, 121, 70, 7.6), 0x9c8a68);
            } else {
                c.rect(64, 29, 114, 7, 0xe6d6b4);
                c.rect(64, 29, 114, 1, 0x9c8a68);
            }
            c.seed(60 + i);
            for (int k = 0; k < 40; k++) { // light brick is full of holes
                double x = c.random(at[0], at[0] + at[2] - 2), y = c.random(at[1], at[1] + at[3] - 1);
                double[] out = span(grownFrom(shell, 121, 70, 7), y + .5), in = span(shell, y + .5);
                if (i >= 4 ? x > 65 && x < 176 && y > 30 && y < 35 : out != null && (in == null || x < in[0] - 1 || x > in[1]) && x > out[0] && x < out[1] - 1) c.rect(x, y, 1, 1, 0xb7a47e);
            }
            c.pop();
        }
    }

    private static final int[] COAL5 = {0x15141a, 0x27272c, 0x474049, 0x5d565f, 0x8b838a};

    private static void dial(SceneCanvas c, View v) {
        face(c, 12, 4, 34, 97, TIMBER);
        c.rect(DIAL_X, DIAL_TOP - 2, 7, DIAL_BOTTOM - DIAL_TOP + 5, 0x15181d);
        for (int y = DIAL_TOP; y <= DIAL_BOTTOM; y++) c.rect(DIAL_X + 2, y, 3, 1, mix(steel(dialK(y)), 0x171317, dialK(y) <= v.pool.kelvin ? 0 : .7));
        double melt = dialY(com.trtr.chem.TRTRSubstances.IRON.meltK());
        c.rect(DIAL_X - 4, melt, 3, 1, 0xe9fbff); // iron melts here
        c.rect(DIAL_X - 3, melt - 1, 1, 3, 0xe9fbff);
        double y = dialY(v.rig.setK);
        face(c, DIAL_X + 5, y - 4, 16, 9, BRASS, 2);
        c.poly(0xffe097, DIAL_X + 6, y, DIAL_X + 1, y - 3, DIAL_X + 1, y + 4);
        // the switch
        face(c, LEVER_X + 2, LEVER_Y + 4, 26, 14, IRON, 2);
        double tip = v.rig.on ? -5 : 8;
        c.line(LEVER_X + 15, LEVER_Y + 11, LEVER_X + 15 + (v.rig.on ? 0 : 9), LEVER_Y + 8 + tip * .6, 0x432921, 4);
        c.line(LEVER_X + 15, LEVER_Y + 11, LEVER_X + 15 + (v.rig.on ? 0 : 9), LEVER_Y + 8 + tip * .6, 0xe3a257, 2);
        c.oval(LEVER_X + 24, LEVER_Y + 14, 2, 2, v.rig.on ? 0x9dff8a : 0x5a2a26);
    }

    // ---- 倒出来以后

    private static void destination(SceneCanvas c, double t, View v) {
        panel(c, DEST_X, 3, DEST_W, 99, TIMBER);
        c.rect(DEST_X + 5, 8, DEST_W - 10, 89, 0x2f211f);
        c.rect(DEST_X + 5, 90, DEST_W - 10, 7, 0x4c342a);
        Poured p = v.poured;
        if (p == null) return;
        if (v.kind == Kind.PUDDLING) {
            for (int i = 0; i < Math.min(8, p.balls); i++) { // pasty balls that a hammer will squeeze the slag out of
                int x = DEST_X + 20 + i % 4 * 22, y = 84 - i / 4 * 14;
                int[] iron = hot(IRON, 1380, .75);
                c.oval(x, y, 9, 7, iron[0]);
                c.oval(x, y - 1, 8, 6, iron[2]);
                c.oval(x - 2, y - 3, 4, 2, iron[3]);
                c.seed(i + 3);
                for (int k = 0; k < 5; k++) c.rect(x + c.random(-6, 4), y + c.random(-3, 3), 3, 1, SLAG[1]);
            }
        } else if (p.ladle) {
            ladle(c, t, p);
        } else {
            c.faded(.28, () -> bucket(c, LADLE_X, 12, 1));
            c.dotBox(LADLE_X - 26, 10, 52, 48, HINT);
        }
        bend(c, p);
        if (v.kind != Kind.PUDDLING && (!p.ladle || p.casts < 0)) ingots(c, p);
    }

    private static final int LADLE_X = DEST_X + 33, LADLE_H = 44;

    private static void bucket(SceneCanvas c, double x, double y, double k) {
        c.poly(0x172029, x - 25, y, x + 25, y, x + 20, y + LADLE_H, x - 20, y + LADLE_H);
        c.poly(0x586970, x - 24, y + 1, x + 24, y + 1, x + 19, y + LADLE_H - 1, x - 19, y + LADLE_H - 1);
        c.poly(0x93a5a5, x - 24, y + 1, x - 18, y + 1, x - 15, y + LADLE_H - 1, x - 19, y + LADLE_H - 1);
        c.poly(0xb9a184, x - 20, y + 1, x + 20, y + 1, x + 16, y + LADLE_H - 4, x - 16, y + LADLE_H - 4);
        c.poly(0x1a1216, x - 17, y + 1, x + 17, y + 1, x + 14, y + LADLE_H - 7, x - 14, y + LADLE_H - 7);
        pin(c, x - 24, y + 12, IRON, 2);
        pin(c, x + 24, y + 12, IRON, 2);
    }

    /** 钢包的口沿在多高。 */
    public static int ladleY(boolean caster) {
        return caster ? 10 : 24;
    }

    /** 钢包：钢水有多满；底下发灰的那一截是来不及放、要凝在里头的。旁边的一条是还能流多久，半分钟一格。 */
    private static void ladle(SceneCanvas c, double t, Poured p) {
        int y = ladleY(p.casts >= 0);
        bucket(c, LADLE_X, y, 1);
        double deep = LADLE_H - 8, high = deep * Math.clamp(p.fill, .06, 1), floor = y + LADLE_H - 7, stuck = p.runs == 0 ? high : p.stuck <= .005 ? 0 : Math.min(high, Math.max(5, high * p.stuck));
        double[] hollow = {LADLE_X - 17, y + 1, LADLE_X + 17, y + 1, LADLE_X + 14, floor, LADLE_X - 14, floor};
        for (int row = (int) (floor - high); row < floor; row++) {
            double[] at = span(hollow, row + .5);
            if (at == null) continue;
            boolean set = row >= floor - stuck;
            c.rect(at[0], row, at[1] - at[0] + 1, 1, set ? row == Math.ceil(floor - stuck) ? 0xe8f6ff : 0x5b7f96 : row < floor - high + 2 ? 0xfff6d8 : steel(p.kelvin));
        }
        if (stuck > 2) for (int i = 0; i < 5; i++) c.line(LADLE_X - 11 + i * 5, floor - stuck + 2, LADLE_X - 8 + i * 5, floor - 1, 0xa9cfe2);
        if (p.runs > 0) c.glow(LADLE_X, floor - high, 24, steel(p.kelvin), .4);
        int x = DEST_X + 68, w = 33;
        timer(c, x, 14, w, p.runs, 0xff9a3c);
        star(c, x - 6, 16);
        if (p.casts >= 0) {
            timer(c, x, 26, w, p.casts, p.strand == Strand.THIN || p.strand == Strand.LIQUID ? 0xff5a48 : 0x9fd0c8);
            c.rect(x - 8, 26, 5, 2, COPPER[3]);
            c.rect(x - 7, 28, 3, 4, 0xffd27a);
            caster(c, t, p, y + LADLE_H);
        }
    }

    /** 雪花：凝住。 */
    private static void star(SceneCanvas c, int x, int y) {
        c.line(x - 2, y, x + 2, y, 0xcfe8ff);
        c.line(x, y - 2, x, y + 2, 0xcfe8ff);
        c.rect(x - 1, y - 1, 1, 1, 0xcfe8ff);
        c.rect(x + 1, y + 1, 1, 1, 0xcfe8ff);
        c.rect(x + 1, y - 1, 1, 1, 0xcfe8ff);
        c.rect(x - 1, y + 1, 1, 1, 0xcfe8ff);
    }

    private static void timer(SceneCanvas c, int x, int y, int w, int seconds, int rgb) {
        c.rect(x - 1, y - 1, w + 2, 7, 0x15111a);
        c.rect(x, y, w, 5, 0x453430);
        c.rect(x, y, Math.min(w, seconds * w / (double) TIMER), 5, rgb);
        for (int i = 1; i * TICK < TIMER; i++) c.rect(x + (double) i * TICK * w / TIMER, y + 3, 1, 2, 0x15111a);
    }

    /** 一整条是几秒，一格是几秒。 */
    private static final int TIMER = 180, TICK = 30;

    /** 连铸机：铜模、夹辊、往下走的坯。漏的时候看得见从哪里漏。 */
    private static void caster(SceneCanvas c, double t, Poured p, int top) {
        int x = LADLE_X, guides = Math.min(7, p.guides);
        double floor = 92, pitch = Math.min(8, (floor - top - 10) / Math.max(1, guides));
        c.rect(x - 3, top, 6, 3, 0xffe08a);
        face(c, x - 9, top + 2, 18, 7, COPPER, 2);
        boolean thin = p.strand == Strand.THIN, liquid = p.strand == Strand.LIQUID;
        double end = thin ? top + 12 : floor;
        for (double y = top + 9; y < end; y++) {
            double down = (y - top - 9) / (floor - top - 9);
            c.rect(x - 3, y, 6, 1, steel(1680 - 420 * down));
            double core = liquid ? 3 : 3 * (1 - down * 1.4);
            if (core > .4) c.rect(x - core / 2, y, core, 1, 0xfffbe6);
        }
        for (int i = 0; i < guides; i++) for (int side = -1; side <= 1; side += 2) {
            double y = top + 12 + i * pitch;
            c.oval(x + side * 6, y, 2, 2, IRON[0]);
            c.rect(x + side * 6 - 1, y - 1, 2, 2, IRON[3]);
            if (!thin) c.rect(x + side * (4 + (t * 9 + i) % 2), y + 2, 1, 1, 0xa8dcf0);
        }
        if (p.strand == Strand.BULGING) c.oval(x, top + 13, 5, 3, 0xffd27a);
        if (thin || liquid) { // it gets out: below the mould when the skin is thin, at the shears when the core is wet
            double y = thin ? top + 13 : floor - 2;
            for (int i = 0; i < 14; i++) {
                double z = (t * 26 + i * 5) % 22, side = (i * 29 % 15 - 7) * .12;
                c.rect(x + side * z * 2.2, y + z * .5 * (thin ? 1 : .15), 2, 2, i % 2 == 0 ? 0xfff0b0 : 0xff8a2c);
            }
            c.glow(x, y, 16, 0xff9a3c, .6);
        }
    }

    /** 折弯试样：软钢对折不裂，中碳弯一半，再硬就断。 */
    private static void bend(SceneCanvas c, Poured p) {
        int x = DEST_X + 62, y = 38;
        c.rect(x - 1, y - 1, 40, 24, 0x15111a);
        c.rect(x, y, 38, 22, 0x453430);
        int[] m = {0x172029, 0x586970, 0xa9b9ba, 0xe9efe0};
        double cx = x + 19, cy = y + 9;
        if (p.bend < .12) { // snapped
            c.line(x + 4, y + 12, x + 16, y + 8, m[0], 5);
            c.line(x + 4, y + 13, x + 15, y + 9, m[2], 3);
            c.line(x + 22, y + 11, x + 33, y + 15, m[0], 5);
            c.line(x + 23, y + 12, x + 33, y + 16, m[2], 3);
            for (int i = 0; i < 4; i++) c.rect(x + 17 + i % 2 * 2, y + 6 + i * 3, 1, 1, m[3]);
            return;
        }
        double half = Math.PI / 2 * p.bend, arm = 13;
        for (int pass = 0; pass < 2; pass++) for (int side = -1; side <= 1; side += 2) {
            double ex = cx + side * Math.cos(half) * arm, ey = cy + Math.sin(half) * arm * .8 - 2, off = side * 2.5 * p.bend;
            c.line(cx + off - 1, cy - 3 + pass, ex + off - 1, ey + pass, pass == 0 ? m[0] : m[2], pass == 0 ? 5 : 3);
        }
        c.rect(cx - 2, cy - 4, 4, 2, m[3]);
        if (p.torn) {
            c.line(cx - 2, cy - 5, cx + 1, cy + 1, 0xff6b57, 2);
            c.line(cx + 2, cy - 5, cx - 1, cy, 0x15111a);
        }
    }

    /** 浇成的钢条，一个方块是几根；有黑窟窿的是锭头，要切掉回炉。 */
    private static void ingots(SceneCanvas c, Poured p) {
        if (p.bars <= 0) return;
        int shown = Math.min(p.ladle ? 15 : 18, p.bars), holed = Math.clamp(Math.round((float) shown * p.heads / p.bars), 1, shown);
        boolean low = p.ladle;
        int x0 = low ? DEST_X + 62 : DEST_X + 12, columns = low ? 5 : 9, y0 = 84;
        for (int i = 0; i < shown; i++) {
            int x = x0 + i % columns * (low ? 7 : 10), y = y0 - i / columns * (low ? 7 : 9), k = low ? 6 : 8;
            c.rect(x, y, k, k, IRON[0]);
            c.rect(x + 1, y + 1, k - 2, k - 2, IRON[3]);
            c.rect(x + 1, y + 1, k - 2, 1, IRON[4]);
            if (i >= shown - holed) c.rect(x + k / 2 - 1, y + k / 2 - 1, 3, 2, 0x15111a);
        }
    }

    // ---- 照这样炼下去

    /** 含碳的高矮，按倍数分：四个点到零点零几，每少一半走一样远。 */
    private static double carbonY(double percent) {
        double share = (Math.log(Math.max(.02, percent)) - Math.log(.02)) / (Math.log(4.5) - Math.log(.02));
        return CARBON_Y + CARBON_H - Math.clamp(share, 0, 1) * CARBON_H;
    }

    /** 五种用处的分界，含碳 %：铁锅铸件、工具、弹簧钢轨、角钢铁板、白铁丝。 */
    private static final double[] GRADES = {2, .6, .25, .08};
    private static final int[] GRADE = {0x3a383e, 0x3a4a78, 0x2f6670, 0x4d7a4c, 0x86824a};

    /** 含碳落在第几档，0 是生铁。 */
    public static int grade(double carbon) {
        int at = 0;
        while (at < GRADES.length && carbon < GRADES[at]) at++;
        return at;
    }

    private static int stage(Stage stage) {
        return switch (stage) {
            case EMPTY -> 0x2a2124;
            case SOLID -> 0x6a7378;
            case SILICON -> 0xd2451e;
            case CARBON -> 0xffe9a0;
            case AFTERBLOW -> 0xa98acb;
            case DONE -> 0x8fd08a;
            case OVERBLOWN -> 0x8a4a2a;
            case FROZEN -> 0x7fb0d8;
        };
    }

    private static void chart(SceneCanvas c, double t, View v) {
        face(c, CHART_X, CHART_Y, CHART_W, CHART_H, BRASS, 3);
        c.rect(CHART_X + 4, CHART_Y + 3, CHART_W - 8, CHART_H - 6, 0x1c171b);
        int n = v.curve.size();
        if (v.curve.stream().anyMatch(point -> point.refined != null)) refining(c, v.curve); else burning(c, v.curve);
        if (v.cursor < 0) return;
        double x = pointX(v.cursor, n);
        int rgb = v.due ? Math.floor(t * 4) % 2 == 0 ? 0xffffff : 0xffb03a : 0xffe3a4;
        c.rect(x - 1, CHART_Y + 2, 3, CHART_H - 5, 0x15111a);
        c.rect(x, CHART_Y + 2, 1, CHART_H - 5, rgb);
        c.poly(0x15111a, x - 6, CHART_Y - 3, x + 7, CHART_Y - 3, x + 1, CHART_Y + 7);
        c.poly(rgb, x - 5, CHART_Y - 2, x + 6, CHART_Y - 2, x + 1, CHART_Y + 5);
    }

    // 精炼的一条：含碳、渣的颜色、磷和硫、合金、热度
    private static final int THIN_Y = CHART_Y + 3, THIN_H = 10, CRUST_Y = THIN_Y + THIN_H + 1, HARM_Y = CRUST_Y + 10, HARM_H = 6, ALLOY_Y = HARM_Y + HARM_H + 1, ALLOY_H = 5, WARM_Y = ALLOY_Y + ALLOY_H + 1, WARM_H = 4;
    /** 磷、硫的高矮，也按倍数分：万分之零点五到千分之二。 */
    private static double harm(double percent) {
        return Math.clamp(Math.log(Math.max(1e-6, percent) / .005) / Math.log(.2 / .005), 0, 1) * HARM_H;
    }

    private static void refining(SceneCanvas c, List<Point> curve) {
        int n = curve.size();
        double from = THIN_Y;
        for (int i = 0; i <= GRADES.length; i++) {
            double to = i < GRADES.length ? THIN_Y + (carbonY(GRADES[i]) - CARBON_Y) * THIN_H / CARBON_H : THIN_Y + THIN_H;
            c.rect(LANE_X, from, LANE_W, Math.round(to) - Math.round(from), GRADE[i]);
            from = to;
        }
        c.rect(LANE_X, HARM_Y - HARM_H, LANE_W, 2 * HARM_H, 0x2a2328);
        c.rect(LANE_X, ALLOY_Y, LANE_W, ALLOY_H, 0x2a2328);
        c.rect(LANE_X, WARM_Y, LANE_W, WARM_H, 0x2a2328);
        double lastY = Double.NaN;
        for (int i = 0; i < LANE_W; i++) {
            Point point = curve.get(pointAt(LANE_X + i, n));
            int x = LANE_X + i;
            Refined at = point.refined;
            if (point.stage == Stage.EMPTY || at == null) continue;
            double y = Math.round(THIN_Y + (carbonY(point.carbon) - CARBON_Y) * THIN_H / CARBON_H);
            if (Double.isNaN(lastY)) lastY = y;
            c.rect(x, Math.min(y, lastY), 1, Math.abs(y - lastY) + 2, 0xfff6d0);
            lastY = y;
            if (at.slag == SlagColour.NONE) c.rect(x, CRUST_Y + 1, 1, 1, i % 4 < 2 ? 0x6b5f5a : 0x1c171b);
            else for (int row = 0; row < 3; row++) c.rect(x, CRUST_Y + row, 1, 1, CRUST[at.slag.ordinal() - 1][(i * 7 + row * 5) % 11 < 2 ? 3 : 2]);
            double phosphorus = harm(at.phosphorus), sulfur = harm(at.sulfur);
            c.rect(x, HARM_Y - phosphorus, 1, phosphorus, at.phosphorus > at.coldShort ? 0xd78cff : 0x7a5a9c);
            c.rect(x, HARM_Y, 1, sulfur, at.sulfur > at.hotShort ? 0xffd83a : 0x94803a);
            if (i % 5 < 2) {
                c.rect(x, HARM_Y - harm(at.coldShort) - .5, 1, 1, 0xe9fbff);
                c.rect(x, HARM_Y + harm(at.hotShort) - .5, 1, 1, 0xe9fbff);
            }
            if (!Double.isNaN(at.kept)) {
                double kept = ALLOY_H * at.kept;
                c.rect(x, ALLOY_Y, 1, ALLOY_H - kept, (i + (i / 2) % 2) % 3 == 0 ? 0xc04a2a : 0x5a2418);
                c.rect(x, ALLOY_Y + ALLOY_H - kept, 1, kept, 0x86d8d0);
            }
            double share = Math.clamp(point.over / 250, -1, 1), high = Math.max(1, Math.abs(share) * WARM_H);
            c.rect(x, WARM_Y + WARM_H - high, 1, high, point.over < 0 ? i % 4 < 2 ? 0x55707f : 0x3b4f5b : mix(0xb8401a, 0xffe08a, share));
        }
        c.rect(LANE_X, HARM_Y, LANE_W, 1, 0x15111a);
    }

    private static void burning(SceneCanvas c, List<Point> curve) {
        int n = curve.size();
        double from = CARBON_Y;
        for (int i = 0; i <= GRADES.length; i++) {
            double to = i < GRADES.length ? carbonY(GRADES[i]) : CARBON_Y + CARBON_H;
            c.rect(LANE_X, from, LANE_W, Math.round(to) - Math.round(from), GRADE[i]);
            from = to;
        }
        c.rect(LANE_X, HEAT_Y, LANE_W, HEAT_H, 0x2a2328);
        if (n == 0) return;
        double lastY = Double.NaN;
        for (int i = 0; i < LANE_W; i++) {
            int at = pointAt(LANE_X + i, n);
            Point point = curve.get(at);
            c.rect(LANE_X + i, STAGE_Y, 1, 2, stage(point.stage));
            if (point.stage == Stage.EMPTY) continue;
            double share = Math.clamp(point.over / 250, -1, 1), high = Math.max(1, Math.abs(share) * HEAT_H);
            boolean solid = point.over < 0 || point.stage == Stage.SOLID;
            if (solid) c.rect(LANE_X + i, HEAT_Y + HEAT_H - high, 1, high, (i + Math.round(high)) % 4 < 2 ? 0x55707f : 0x3b4f5b);
            else c.rect(LANE_X + i, HEAT_Y + HEAT_H - high, 1, high, mix(0xb8401a, 0xffe08a, share));
            double y = Math.round(carbonY(point.carbon));
            if (!point.pours) c.rect(LANE_X + i, y, 1, CARBON_Y + CARBON_H - y, mix(0x1c171b, GRADE[grade(point.carbon)], .5));
            if (Double.isNaN(lastY)) lastY = y;
            c.rect(LANE_X + i, Math.min(y, lastY), 1, Math.abs(y - lastY) + 2, point.pours ? 0xfff6d0 : 0x9a8f86);
            lastY = y;
        }
        c.dots(LANE_X, HEAT_Y + HEAT_H - 60.0 / 250 * HEAT_H, LANE_X + LANE_W, HEAT_Y + HEAT_H - 60.0 / 250 * HEAT_H, 0xe9fbff, 4); // cooler than this and some of it skulls in the vessel
    }

    private BathScene() {}
}
