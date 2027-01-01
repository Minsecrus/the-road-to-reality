package com.trtr.scene;

import static com.trtr.scene.Pal.*;

import java.util.BitSet;
import java.util.List;

import com.trtr.crafting.MoldClay;

/** 刻范界面的画面：左边样式栏，中间泥坯，右边刮刀、挖出来的泥、抹板和备用的范坯。只用 JDK。 */
public final class MoldScene {
    /** 泥面第一格在画面里的位置；一格两个像素。 */
    public static final int GRID_X = 84, GRID_Y = 28, CELL = 2;
    private static final int STYLES_TOP = 8, STYLES_HEIGHT = 136, TILE = 41;

    /**
     * 要画的一切。styles 是形状的名字，chosen 是照着刮的那一种；clay 为 null 是台上没有泥坯。
     * press 是指着的样板会压出的形状，没有就给 null；patching 是手里拿着泥团；spares 是还有几块范坯。
     */
    public record View(List<String> styles, String chosen, MoldClay clay, String press, boolean patching, int spares) {}

    /** 第 index 种样式的格子：y 和高。种类再多也都排得下，只是矮一些。 */
    public static int[] tile(int index, int count) {
        int pitch = Math.min(TILE + 5, STYLES_HEIGHT / Math.max(1, count));
        return new int[] {STYLES_TOP + pitch * index, pitch - 1};
    }

    public static void paint(SceneCanvas c, View view) {
        room(c);
        styles(c, view);
        table(c);
        if (view.clay() == null) c.dotBox(78, 24, 172, 94, HINT); else clay(c, view);
        tools(c, view);
        c.glow(164, 50, 104, 0xffbd6b, .13);
    }

    private static void room(SceneCanvas c) {
        c.push();
        c.translate(-8, -8);
        SceneArt.workshop(c);
        c.pop();
        c.seed(301);
        for (int i = 0; i < 12; i++) {
            c.rect(i * 32 - 8, 0, 31, 60, 0x493128);
            c.rect(i * 32 - 8, 0, 2, 59, 0x65402b);
            for (int j = 0; j < 12; j++) c.rect(i * 32 - 8 + c.random(2, 28), c.random(0, 54), 1, c.random(3, 17), c.pick(0x392526, 0x513629, 0x69402a));
        }
    }

    private static void styles(SceneCanvas c, View view) {
        SceneArt.panel(c, 13, 4, 50, 142, TIMBER);
        int count = view.styles().size();
        for (int i = 0; i < count; i++) {
            int[] tile = tile(i, count);
            int y = tile[0], h = tile[1];
            boolean on = view.styles().get(i).equals(view.chosen());
            SceneArt.face(c, 17, y, 42, h, on ? BRASS : TIMBER);
            c.rect(19, y + 2, 38, h - 4, on ? 0x956840 : 0x573628);
            MoldArt.draw(c, view.styles().get(i), 21, y + 2, 34, h - 4, on ? BRASS : RAW);
        }
    }

    private static void table(SceneCanvas c) {
        SceneArt.panel(c, 68, 8, 194, 136, TIMBER);
        for (int i = 0; i < 3; i++) {
            c.rect(72, 12 + i * 43, 186, 42, 0xa3653c);
            for (int j = 0; j < 32; j++) c.rect(c.random(73, 226), c.random(13, 50) + i * 43, c.random(4, 30), 1, c.pick(0x8e5334, 0xa66c42, 0xb37544, 0x85492e));
        }
        for (int x : new int[] {77, 252}) for (int y : new int[] {17, 134}) SceneArt.pin(c, x, y, BRASS, 2);
    }

    private static void clay(SceneCanvas c, View view) {
        c.oval(164, 122, 88, 10, 0x673721);
        SceneArt.face(c, 76, 20, 176, 102, RAW, 6);
        c.rect(79, 26, 170, 83, 0xc08b68);
        for (int i = 0; i < 150; i++) c.rect(c.random(80, 242), c.random(27, 106), c.random(1, 5), 1, c.pick(0xae7358, 0xcc9b79, 0xc28a6e));
        MoldClay clay = view.clay();
        boolean preview = view.press() != null;
        BitSet outline = MoldArt.outline(preview ? view.press() : view.chosen());
        boolean done = !preview && clay.fit(outline).good();
        for (int y = 0; y < MoldClay.HEIGHT; y++) {
            for (int x = 0; x < MoldClay.WIDTH; x++) {
                int at = y * MoldClay.WIDTH + x, u = GRID_X + x * CELL, v = GRID_Y + y * CELL;
                boolean wanted = outline.get(at);
                if (clay.dug(x, y)) {
                    boolean top = !clay.dug(x, y - 1), low = !clay.dug(x, y + 1), side = !clay.dug(x - 1, y);
                    c.rect(u, v, 2, 2, top ? 0x281c1f : side ? 0x39252b : low ? 0x996141 : (x * 7 + y * 13) % 11 != 0 ? 0x543127 : 0x613a2b);
                    if (!preview && !wanted && (x + y) % 3 == 0) c.rect(u, v, 1, 1, 0xff9a6a); // past the line
                } else if (wanted && preview) {
                    c.rect(u, v, 2, 2, (x + y) % 2 != 0 ? 0x8a5a44 : 0x7b4c39);
                }
                if (!wanted || inner(outline, x, y)) continue;
                // the outline: dashes while there is clay to take out, one unbroken line once it is good
                if (done) {
                    if (!outline.get(at - 1)) c.rect(u, v, 1, 2, 0xffe0a3);
                    if (!outline.get(at + 1)) c.rect(u + 1, v, 1, 2, 0xffe0a3);
                    if (y == 0 || !outline.get(at - MoldClay.WIDTH)) c.rect(u, v, 2, 1, 0xffe0a3);
                    if (!outline.get(at + MoldClay.WIDTH)) c.rect(u, v + 1, 2, 1, 0xffe0a3);
                }
                else if ((2 * x + y) % 4 < 2) c.rect(u, v, 1, 1, 0xfff0cf); // breaks up edges of any slope
            }
        }
        if (done) {
            for (int[] h : new int[][] {{80, 1}, {247, -1}}) {
                for (int[] v : new int[][] {{30, 1}, {104, -1}}) {
                    c.rect(Math.min(h[0], h[0] + h[1] * 9), v[0], 10, 2, 0xffe0ac);
                    c.rect(h[0], Math.min(v[0], v[0] + v[1] * 7), 2, 8, 0xffe0ac);
                }
            }
        }
        c.seed(44);
        for (int i = 0; i < Math.min(16, clay.heap() / 55.0); i++) SceneArt.rock(c, c.random(92, 236), c.random(126, 133), c.random(2, 4), RAW);
    }

    private static boolean inner(BitSet outline, int x, int y) {
        int at = y * MoldClay.WIDTH + x;
        return x > 0 && y > 0 && x < MoldClay.WIDTH - 1 && y < MoldClay.HEIGHT - 1
                && outline.get(at - 1) && outline.get(at + 1) && outline.get(at - MoldClay.WIDTH) && outline.get(at + MoldClay.WIDTH);
    }

    private static void tools(SceneCanvas c, View view) {
        tray(c, 4, 40, !view.patching());
        tray(c, 46, 30, view.patching());
        tray(c, 78, 26, false);
        c.poly(0x291e21, 276, 37, 281, 24, 290, 18, 296, 23, 289, 33);
        c.poly(0x9babb1, 277, 36, 282, 24, 290, 20, 294, 23);
        c.poly(0x64686b, 277, 36, 294, 22, 295, 24, 288, 32);
        c.line(291, 21, 318, 10, 0x38211b, 7);
        c.line(292, 21, 318, 10, 0xc78a43, 4);
        c.line(292, 20, 318, 9, 0xecb55e, 1);
        c.seed(70);
        double lump = view.clay() == null ? 0 : Math.min(9, view.clay().heap() / 90.0);
        if (lump < .3) c.dotBox(286, 52, 26, 16, 0xb98f6c);
        for (int i = 0; i < Math.ceil(lump); i++) SceneArt.rock(c, c.random(284, 314), c.random(60, 69), c.random(4, 6), RAW);
        SceneArt.face(c, 276, 85, 34, 12, TIMBER);
        c.rect(278, 87, 30, 2, 0xe9b27a);
        SceneArt.face(c, 308, 88, 16, 6, TIMBER);
        SceneArt.face(c, 268, 106, 62, 40, TIMBER);
        for (int i = 0; i < Math.min(view.spares(), 3); i++) {
            SceneArt.face(c, 273, 131 - 9 * i, 52, 13, RAW);
            c.rect(278, 135 - 9 * i, 28, 1, 0xecd1a1);
        }
    }

    private static void tray(SceneCanvas c, int y, int h, boolean held) {
        SceneArt.face(c, 268, y, 62, h, held ? BRASS : TIMBER);
        c.rect(271, y + 3, 56, h - 7, held ? 0x956840 : 0x573628);
    }

    private MoldScene() {}
}
