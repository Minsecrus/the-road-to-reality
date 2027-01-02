package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.multiblock.Cell;
import com.trtr.process.ConverterBath;
import com.trtr.process.SteelCasting.Strand;
import com.trtr.process.SteelTrial;
import com.trtr.process.SteelTrial.Stage;
import com.trtr.process.Steelmaking;
import com.trtr.scene.BathScene.Kind;
import com.trtr.scene.BathScene.Point;
import com.trtr.scene.BathScene.Pool;
import com.trtr.scene.BathScene.Poured;
import com.trtr.scene.BathScene.Rig;
import com.trtr.scene.BathScene.View;

/** 四种炼钢炉的关键状态；转炉的曲线是真推出来的一炉标准生铁。 */
final class BathSheets {
    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        ConverterBath standard = new ConverterBath();
        standard.accept(Steelmaking.standardPig(1000));
        List<Point> blow = curve(SteelTrial.plan(new SteelTrial.Converter(standard, 1, Cell.Lining.ACIDIC)));
        int good = 0;
        while (blow.get(good).stage() != Stage.DONE) good++;
        int drop = good;
        Rig blown = new Rig(true, false, 0, 0, 0, 0, 0, false, .8, 0), rest = new Rig(false, false, 0, 0, 0, 0, 0, false, .2, 0);
        sheets.put("bath_converter_silicon", c -> BathScene.paint(c, 1.1, new View(Kind.CONVERTER, new Pool(Stage.SILICON, 1600, 4, 1, .1, 0), blown, blow, drop, false,
                new Poured(true, .42, .2, 1890, 66, 62, 2, Strand.SOUND, 100, 18, .9, false, 0))));
        sheets.put("bath_converter_carbon", c -> BathScene.paint(c, 2.3, new View(Kind.CONVERTER, new Pool(Stage.CARBON, 1800, 2.1, .95, .3, 0), blown, blow.subList(40, blow.size()), 12, false,
                new Poured(false, 0, 0, 1830, 0, -1, 0, null, 98, 17, .25, false, 0))));
        sheets.put("bath_converter_over", c -> BathScene.paint(c, .8, new View(Kind.CONVERTER, new Pool(Stage.OVERBLOWN, 1905, .03, .9, .5, 0), blown, blow.subList(drop, blow.size()), 0, true,
                new Poured(true, .4, 0, 1895, 70, 9, 2, Strand.THIN, 90, 5, .5, true, 0))));
        sheets.put("bath_converter_frozen", c -> BathScene.paint(c, .8, new View(Kind.CONVERTER, new Pool(Stage.FROZEN, 1500, 3, .8, .1, 1), rest, List.of(new Point(3, -40, Stage.FROZEN, false)), -1, false,
                null)));
        List<Point> hearth = new ArrayList<>();
        for (int i = 0; i < 160; i++) hearth.add(new Point(Math.max(.02, 2.2 - Math.max(0, i - 40) * .019), i < 40 ? -200 + i * 5 : 60 + i * .7, i < 40 ? Stage.SOLID : i < 50 ? Stage.SILICON : i < 155 ? Stage.CARBON : Stage.DONE, i > 41));
        sheets.put("bath_hearth_melting", c -> BathScene.paint(c, 1.3, new View(Kind.OPEN_HEARTH, new Pool(Stage.SOLID, 1500, 2.2, .7, .1, .7), new Rig(true, false, 7, 5, 1, 0, 0, false, 1, 0), hearth, 120, false,
                new Poured(false, 0, 0, 1940, 0, -1, 0, null, 140, 25, .55, false, 0))));
        sheets.put("bath_hearth_boiling", c -> BathScene.paint(c, 2, new View(Kind.OPEN_HEARTH, new Pool(Stage.CARBON, 1940, .9, .9, .35, 0), new Rig(true, false, 12, 0, 2, 0, 0, false, 1, 0), hearth.subList(100, 160), 30, false,
                new Poured(true, .8, .1, 1935, 95, 88, 5, Strand.BULGING, 180, 32, .7, false, 0))));
        List<Point> puddle = new ArrayList<>();
        for (int i = 0; i < 160; i++) puddle.add(new Point(Math.max(.05, 4 - i * .025), 180 - i * 2.2, i < 40 ? Stage.SILICON : i < 159 ? Stage.CARBON : Stage.DONE, i > 0));
        sheets.put("bath_puddling", c -> BathScene.paint(c, 1.9, new View(Kind.PUDDLING, new Pool(Stage.CARBON, 1660, 1.8, .9, .3, 0), new Rig(true, true, 9, 0, 0, 0, 0, false, 1, 0), puddle.subList(80, 160), 79, false,
                new Poured(false, 0, 0, 1660, 0, -1, 0, null, 18, 3, .97, false, 8))));
        List<Point> arc = new ArrayList<>();
        for (int i = 0; i < 100; i++) arc.add(new Point(1.6 - .004 * i, -150 + i * 4, i < 38 ? Stage.SOLID : i < 70 ? Stage.CARBON : Stage.DONE, true));
        sheets.put("bath_arc_melting", c -> BathScene.paint(c, 1.37, new View(Kind.ARC, new Pool(Stage.SOLID, 1450, 1.6, .7, .2, .6), new Rig(true, false, 0, 0, 0, 2.3, 2000, true, 1, .67), arc, 60, false,
                new Poured(true, .2, 1, 1700, 0, -1, 0, null, 30, 5, .3, false, 0))));
        sheets.put("bath_arc_off", c -> BathScene.paint(c, 1.37, new View(Kind.ARC, new Pool(Stage.DONE, 1990, .4, .8, .15, 0), new Rig(false, false, 0, 0, 0, .6, 2400, false, 1, 0), arc.subList(70, 100), 0, true,
                new Poured(true, .2, 0, 1970, 77, -1, 0, null, 30, 5, .6, false, 0))));
    }

    private static List<Point> curve(SteelTrial.Plan plan) {
        List<Point> out = new ArrayList<>();
        for (SteelTrial.Moment each : plan.moments()) out.add(new Point(each.carbon(), each.kelvin() - each.freezingK(), each.stage(), each.pours()));
        return out;
    }

    private BathSheets() {}
}
