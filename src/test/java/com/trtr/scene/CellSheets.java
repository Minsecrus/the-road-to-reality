package com.trtr.scene;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.process.CellTrial.End;
import com.trtr.scene.CellScene.Kind;
import com.trtr.scene.CellScene.Slide;
import com.trtr.scene.CellScene.View;

/** 电解槽的关键状态：铜精炼、盐水吹热了、槽太多、铝槽化料、阳极效应、电镀。 */
final class CellSheets {
    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        sheets.put("cell_copper", c -> CellScene.paint(c, 1.2, new View(Kind.COPPER, true, 14, 62, 14, 64, 0x2f7fd0, .8, 305, false, false, .7, .35, .5, .4, false, null, 0,
                slides(.5, .5, .15, .25, .8, .78, .7, .4, new double[0], new double[] {.05}, -1), End.NO_ANODE, .6)));
        sheets.put("cell_brine_hot", c -> CellScene.paint(c, 2.4, new View(Kind.DIAPHRAGM, true, 20, 73, 46, 72, 0x9fc4a8, .9, 342, false, false, 1, .05, 0, 1, false, null, 0,
                slides(1, 1, .6, .55, .8, .85, .5, .5, new double[] {1}, new double[0], 0), End.SPENT, .52)));
        sheets.put("cell_too_many", c -> CellScene.paint(c, .4, new View(Kind.MERCURY, false, 26, 113, 83, 113, 0x9fc4a8, .6, 300, false, false, 1, .5, 0, 0, false, null, 0,
                slides(1, 1, .1, .1, .7, .7, .9, .9, new double[] {1}, new double[] {.5}, 3), End.TOO_MANY_VOLTS, 0)));
        sheets.put("cell_zinc", c -> CellScene.paint(c, 1.7, new View(Kind.ZINC, true, 30, 92, 78, 95, 0xb7c9cc, .7, 320, false, false, 1, .6, 0, .7, false, null, 0,
                slides(.75, .75, .35, .4, .9, .5, .9, .9, new double[] {1}, new double[0], 2), End.SPENT, .8)));
        sheets.put("cell_aluminium_cold", c -> CellScene.paint(c, 1.7, new View(Kind.ALUMINIUM, true, 20, 84, 34, 84, 0xf3e7d0, .7, 620, true, true, .5, 0, 0, .5, false, null, 0,
                slides(1, 1, .25, .8, .6, .45, .5, .4, new double[] {.78}, new double[] {.1}, -1), End.GOES_ON, 1)));
        sheets.put("cell_aluminium", c -> CellScene.paint(c, 2.9, new View(Kind.ALUMINIUM, true, 20, 84, 34, 84, 0xf3e7d0, .8, 1280, true, false, .35, .4, 0, 1, false, null, 0,
                slides(1, 1, .83, .83, .5, .12, .35, .1, new double[] {.78}, new double[] {.1}, -1), End.STARVED, .7)));
        sheets.put("cell_starved", c -> CellScene.paint(c, .33, new View(Kind.ALUMINIUM, true, 20, 84, 34, 84, 0xf3e7d0, .6, 1280, true, false, .8, .5, 0, 1, true, null, 0,
                slides(1, 1, .83, .83, .08, .08, .8, .8, new double[] {.78}, new double[] {.1}, -1), End.STARVED, 0)));
        int[] sword = new int[256];
        for (int i = 0; i < 12; i++) for (int k = -1; k < 2; k++) sword[Math.clamp((13 - i) * 16 + 2 + i + k, 0, 255)] = 0xFF9AA6AE;
        sheets.put("cell_plating", c -> CellScene.paint(c, .9, new View(Kind.PLATING, true, 2, 4, 4, 4, 0xc8d4d6, .75, 296, false, false, 1, 0, 0, .2, false, sword, .45,
                slides(.25, .25, .05, .05, .6, .55, .45, 1, new double[] {1}, new double[] {.1}, -1), End.COATED, .25)));
        sheets.put("cell_no_vat", c -> CellScene.paint(c, .9, new View(Kind.WATER, false, 3, 6, 5, 6, 0x9fb4c0, -1, 293, false, false, 1, 0, 0, 0, false, null, 0,
                slides(.5, .5, 0, 0, 0, 0, .1, .1, new double[] {1}, new double[] {.1}, -1), End.NOT_READY, 0)));
    }

    private static List<Slide> slides(double a, double aLater, double k, double kLater, double s, double sLater, double p, double pLater, double[] heat, double[] strength, int held) {
        return Arrays.asList(new Slide(a, aLater, new double[0], held == 0), new Slide(k, kLater, heat, held == 1), new Slide(s, sLater, strength, held == 2), new Slide(p, pLater, new double[0], held == 3));
    }

    private CellSheets() {}
}
