package com.trtr.scene;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.scene.RectifyScene.Line;
import com.trtr.scene.RectifyScene.Step;
import com.trtr.scene.RectifyScene.View;

/** 精馏柱的几个时候：空着、三节小回流、六节大回流、蒸到了底。数是照三氯氢硅抄的大概，只为看画面。 */
final class RectifySheets {
    private static final List<Step> STEPS = List.of(new Step(2, .35, .14), new Step(5, .5, .29), new Step(10, .6, .52), new Step(20, .68, 1));

    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        sheets.put("rectify_none", c -> RectifyScene.paint(c, 1.2, new View(0, 6, 0, false, 293, 293, 0, 0, 0, lines(1), 14, STEPS, 0)));
        sheets.put("rectify_three", c -> RectifyScene.paint(c, 1.2, new View(3, 6, .7, true, 307, 305, 5, .4, 1, lines(1), 14, STEPS, 0)));
        sheets.put("rectify_six", c -> RectifyScene.paint(c, 2.1, new View(6, 6, .7, true, 309, 305, 5, .8, 0, lines(1.4), 14, STEPS, 3)));
        sheets.put("rectify_tails", c -> RectifyScene.paint(c, 2.1, new View(3, 6, .15, false, 318, 306, 2, 0, 2, lines(1.35), 14, STEPS, 2)));
    }

    private static List<Line> lines(double k) {
        return List.of(line(0xff6a5a, 17.3, .65 * k), line(0xb58cff, 17.3, 1.3 * k), line(0xaab4ba, 15, 4 * k));
    }

    private static Line line(int rgb, double from, double each) {
        double[] log = new double[7];
        for (int i = 0; i < 7; i++) log[i] = Math.max(from - 7, from - each * i);
        return new Line(rgb, log);
    }

    private RectifySheets() {}
}
