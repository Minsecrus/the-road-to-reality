package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryRules.Outcome;
import com.trtr.scene.BloomeryScene.Bellow;
import com.trtr.scene.BloomeryScene.Layer;
import com.trtr.scene.BloomeryScene.View;
import com.trtr.scene.CrucibleScene.Blower;

/** 块炼炉的关键状态，从冷炉缺炭到开门取坯。 */
final class ShaftSheets {
    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        Bellow rest = new Bellow(Blower.HAND, 0);
        sheets.put("bloomery_warming", c -> BloomeryScene.paint(c, 1.2, new View(640, true, 3, column(2, 0, 640), .3, null, false, 4, 0, 0, 0, Outcome.NONE, false, false, 0,
                List.of(), false, new double[] {BloomeryRules.HOT_THROUGH_K}, 1550)));
        sheets.put("bloomery_loading", c -> BloomeryScene.paint(c, .7, new View(1180, true, 4, column(1, 9, 1180), .6, new Layer(0, 2, 0, 293, 0, 0), true, 0, .05, 0, 14, Outcome.WROUGHT, false, false, 2,
                List.of(rest), true, new double[] {1450}, 1550)));
        sheets.put("bloomery_running", c -> BloomeryScene.paint(c, 2.1, new View(1560, true, 5, column(0, 17, 1560), .2, null, false, 0, .78, 12, 26, Outcome.STEELY, false, true, 3,
                List.of(new Bellow(Blower.HAND, .7), new Bellow(Blower.TREADLE, 0), new Bellow(Blower.SHAFT, .4)), false, new double[] {1450}, 1700)));
        sheets.put("bloomery_too_much_ore", c -> BloomeryScene.paint(c, .2, new View(293, false, 4, heavy(), 0, null, false, 2, 0, 0, 5, Outcome.COLD, false, false, 0,
                List.of(rest), false, new double[] {1450}, 1550)));
        sheets.put("bloomery_pig", c -> BloomeryScene.paint(c, 1.5, new View(1690, true, 3, column(0, 6, 1690), .5, null, false, 0, .5, 1, 3, Outcome.CAST_IRON, false, false, 2,
                List.of(rest, rest), false, new double[] {1450}, 1720)));
        sheets.put("bloomery_done", c -> BloomeryScene.paint(c, 1, new View(1240, false, 4, List.of(), 0, null, false, 0, .15, 22, 22, Outcome.WROUGHT, true, false, 0,
                List.of(rest), false, new double[0], 0)));
    }

    /** fuel 层光是炭，上面 mixed 层一份炭一份矿；越往下越热，矿越黑，近炉缸的见了铁。 */
    private static List<Layer> column(int fuel, int mixed, double hearthK) {
        List<Layer> out = new ArrayList<>();
        for (int i = 0; i < fuel + mixed; i++) {
            double k = BloomeryRules.shaftK(hearthK, i), done = Math.clamp((k - 850) / 600, 0, 1);
            out.add(i < fuel ? new Layer(2, 0, 0, k, 0, 0) : new Layer(1, 1, i % 3 == 0 ? 1 : 0, k, done * done * .8, Math.min(1, done * 2)));
        }
        return out;
    }

    private static List<Layer> heavy() {
        List<Layer> out = new ArrayList<>();
        for (int i = 0; i < 10; i++) out.add(new Layer(1, 2, 0, 293, 0, 0));
        out.add(new Layer(0, 2, 0, 293, 0, 0));
        return out;
    }

    private ShaftSheets() {}
}
