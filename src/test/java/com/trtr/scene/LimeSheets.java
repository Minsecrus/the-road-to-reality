package com.trtr.scene;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.process.LimeTrial;
import com.trtr.scene.CrucibleScene.Blower;
import com.trtr.scene.LimeScene.Kind;
import com.trtr.scene.LimeScene.Piece;
import com.trtr.scene.LimeScene.View;
import com.trtr.scene.LimeScene.Ware;

/** 石灰竖窑的关键状态：凉窑装料、烧着一柱、接着烧、高窑、封着顶的窑。 */
final class LimeSheets {
    private static final double[] NEED = {LimeTrial.CALCINES_K};

    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        sheets.put("lime_cold", c -> LimeScene.paint(c, 1, new View(new double[] {293, 293, 293}, false, true, pieces(5, 0), List.of(Kind.COAL, Kind.COAL), false, shelf(9, 2), null, -1, 0, 3, 9, 0, 0,
                NEED, 1380, 4.45, 2.3, false, null, 0)));
        sheets.put("lime_first", c -> LimeScene.paint(c, 1.4, new View(new double[] {1190, 1010, 830}, true, true, pieces(4, .5), List.of(), true, shelf(9, 0), null, -1, 0, 6, 0, .4, 1,
                NEED, 1400, 4.45, 2.3, false, null, 0)));
        sheets.put("lime_going", c -> LimeScene.paint(c, 2.2, new View(new double[] {1210, 1120, 980}, true, true, pieces(12, .7), List.of(), true, shelf(9, 3), null, -1, 0, 2, 0, .8, 9,
                NEED, 1420, 4.45, 2.3, true, Blower.HAND, .6)));
        double[] tall = new double[9];
        for (int i = 0; i < 9; i++) tall[i] = 1230 - 62 * i;
        sheets.put("lime_tall", c -> LimeScene.paint(c, .8, new View(tall, true, true, pieces(33, .4), List.of(), true, shelf(27, 20), null, -1, 0, 5, 0, 0, 30,
                NEED, 1480, 3.14, 2.19, true, Blower.SHAFT, .3)));
        sheets.put("lime_domed", c -> LimeScene.paint(c, .8, new View(new double[] {1420, 1300, 1190, 1090}, true, false, List.of(), List.of(), false, shelf(27, 14), picture(0x4f88c9), 14, 5, 0, 0, 1.2, 0,
                new double[] {1500}, 1390, 0, 0, false, Blower.HAND, 0)));
    }

    private static List<Piece> pieces(int count, double baked) {
        List<Piece> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(i % 3 == 0 ? new Piece(i == 9 ? Kind.MARL : Kind.STONE, Math.max(0, baked - i * .12)) : new Piece(Kind.COAL, 0));
        return out;
    }

    private static List<Ware> shelf(int slots, int filled) {
        List<Ware> out = new ArrayList<>();
        for (int i = 0; i < slots; i++) out.add(i < filled ? new Ware(picture(i % 2 == 0 ? 0xb07a58 : 0xe0d6c2), i * .1 % 1) : null);
        return out;
    }

    private static int[] picture(int rgb) {
        int[] out = new int[256];
        Arrays.fill(out, 0);
        for (int y = 4; y < 14; y++) for (int x = 2; x < 14; x++) out[y * 16 + x] = 0xFF000000 | (y < 6 ? Pal.mix(rgb, 0xffffff, .4) : x > 11 ? Pal.mix(rgb, 0, .4) : rgb);
        return out;
    }

    private LimeSheets() {}
}
