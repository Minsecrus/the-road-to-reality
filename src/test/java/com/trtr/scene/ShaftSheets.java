package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.crafting.KnappingPattern;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BlastFurnaceRules.State;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryRules.Outcome;
import com.trtr.scene.BloomeryScene.Bellow;
import com.trtr.scene.BloomeryScene.Layer;
import com.trtr.scene.BloomeryScene.View;
import com.trtr.scene.CrucibleScene.Blower;

/** 块炼炉的关键状态，从冷炉缺炭到开门取坯。 */
final class ShaftSheets {
    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        blast(sheets);
        List<Integer> shapes = List.of(KnappingPattern.BLADE, KnappingPattern.HAND_AXE, KnappingPattern.SPEAR_POINT, KnappingPattern.ARROWHEAD, KnappingPattern.SCRAPER);
        int full = KnappingPattern.FULL, half = full & ~0b10001_00001_10000_10001_11011, slipped = half & ~(1 << 2 | 1 << 7);
        List<Boolean> all = List.of(true, true, true, true, true);
        sheets.put("knapping_fresh", c -> KnapScene.paint(c, 1, new KnapScene.View(shapes, all, 0, full, 0, 5, false, false, 3)));
        sheets.put("knapping_half", c -> KnapScene.paint(c, 1, new KnapScene.View(shapes, List.of(true, false, false, true, false), 0, half, 0, 7, true, true, 2)));
        sheets.put("knapping_ruined", c -> KnapScene.paint(c, 1, new KnapScene.View(shapes, List.of(false, false, false, true, false), 0, slipped, 0, -1, true, false, 0)));
        sheets.put("knapping_done", c -> KnapScene.paint(c, 1, new KnapScene.View(shapes, all, 1, 0, KnappingPattern.HAND_AXE, -1, false, false, 1)));
        sheets.put("boiler_bare", c -> BoilerScene.paint(c, 1, new BoilerScene.View(0, .3, false, 0, .5, false, false, false, false, false, false, false, 0, 0, 0, false, 0, 0, -1, 0, false)));
        sheets.put("boiler_running", c -> BoilerScene.paint(c, 1.4, new BoilerScene.View(1, .72, true, 4.8, 5, true, true, false, true, true, false, true, .8, 12, .1, true, 0, .8, -1, 320, false)));
        sheets.put("boiler_low", c -> BoilerScene.paint(c, .6, new BoilerScene.View(0, .07, true, .42, .5, true, true, false, false, false, false, true, 1, 9, .02, true, .15, 1, 22, 260, false)));
        sheets.put("boiler_dry_blind", c -> BoilerScene.paint(c, 2.3, new BoilerScene.View(0, 0, false, .2, .5, false, false, false, true, true, true, true, .7, 20, .3, true, 1, 0, 0, 500, true)));
        sheets.put("boiler_venting", c -> BoilerScene.paint(c, .9, new BoilerScene.View(2, .55, true, 16.5, 15, true, true, true, true, false, false, true, .3, 4, .3, true, 0, 0, -1, 90, false)));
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

    private static void blast(Map<String, Consumer<SceneCanvas>> sheets) {
        double[] need = {BlastFurnaceRules.PIG_MELT_K};
        List<BlastScene.Layer> good = batches(6, .1, .8, .12, State.RUNNING), short1 = new ArrayList<>(batches(3, .1, .8, .12, State.RUNNING));
        short1.add(new BlastScene.Layer(.3, .35, 0, State.COLD));
        List<BlastScene.Layer> basic = new ArrayList<>(batches(4, .1, .8, .12, State.RUNNING));
        basic.add(new BlastScene.Layer(.1, .6, .4, State.FROZEN));
        sheets.put("blast_cold", c -> BlastScene.paint(c, 1, new BlastScene.View(7, false, false, false, 293, 0, 293, 1, true, true, true, batches(2, 0, 1, 0, State.IDLE), 0, 0, Double.NaN,
                false, false, false, new BlastScene.Layer(.2, 0, 0, State.IDLE), true, Double.NaN, need, 0)));
        sheets.put("blast_running", c -> BlastScene.paint(c, 1.7, new BlastScene.View(7, true, false, false, 1760, 1, 700, 2, true, true, true, good, .6, .35, 1.1,
                true, false, false, null, false, 1.8, need, 1750)));
        sheets.put("blast_short_of_coke", c -> BlastScene.paint(c, 2.2, new BlastScene.View(9, true, false, false, 1520, .6, 293, 1, true, true, true, short1, .2, .7, .6,
                false, false, true, null, false, .5, need, 1400)));
        sheets.put("blast_full", c -> BlastScene.paint(c, .4, new BlastScene.View(8, true, false, false, 1700, 1, 293, 1, true, true, true, basic, .95, .3, 1.4,
                true, true, false, null, false, .6, need, 1600)));
        sheets.put("blast_frozen", c -> BlastScene.paint(c, .4, new BlastScene.View(7, false, true, false, 820, 0, 293, 0, false, true, true, batches(3, .2, .5, .3, State.FROZEN), .5, .4, 1.5,
                false, false, false, null, false, Double.NaN, need, 0)));
    }

    private static List<BlastScene.Layer> batches(int count, double ore, double coke, double flux, State state) {
        List<BlastScene.Layer> out = new ArrayList<>();
        for (int i = 0; i < count; i++) out.add(new BlastScene.Layer(ore, coke, flux, state));
        return out;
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
