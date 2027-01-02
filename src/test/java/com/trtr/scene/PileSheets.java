package com.trtr.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.process.PileControl;
import com.trtr.process.PileRules;
import com.trtr.process.PileTrial;
import com.trtr.process.PileTrial.Fan;
import com.trtr.process.PileTrial.Rod;

/** 七米见方的石墨堆，真推出来的几个时候：起堆、带负荷、停了堆、冷却没了。 */
final class PileSheets {
    private static final PileRules.Lattice SEVEN = new PileRules.Lattice(280, 0, 63, 252, 1, 0, 0, 0, 7, 7, 7);

    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        PileTrial.Pile start = new PileTrial.Pile(new PileRules.Core(), SEVEN, Collections.nCopies(6, new Rod(0, 7, 1)), Collections.nCopies(3, new Fan(1, 1, null, false)), true, true, PileControl.watts(7), false);
        PileTrial.Pile running = PileTrial.after(start, 293, 1800);
        sheets.put("pile_starting", c -> PileScene.paint(c, 1.2, view(start, 7, -1, .8)));
        sheets.put("pile_running", c -> PileScene.paint(c, 1.2, view(running, 7, -1, .8)));
        sheets.put("pile_setting", c -> PileScene.paint(c, 1.2, view(running, 7, 0, .8)));
        PileTrial.Pile down = new PileTrial.Pile(running.core(), SEVEN, Collections.nCopies(6, new Rod(0, 7, 1)), Collections.nCopies(3, new Fan(0, 1, null, false)), true, true, running.target(), true);
        sheets.put("pile_tripped_dry", c -> PileScene.paint(c, 1.2, view(down, 7, -1, 0)));
        sheets.put("pile_none", c -> PileScene.paint(c, 1.2, new PileScene.View(new PileScene.Pile(0, 0, 0, 0, 0, 0, 0, false, 0),
                new PileScene.Desk(false, 0, 0, 293, 0, 0, 0, 0, 0, 0, -1, PileControl.settings(), false, false), List.of(), PileRules.TRIP_K, PileRules.DAMAGE_K, PileRules.VISIBLE_WATTS)));
    }

    private static PileScene.View view(PileTrial.Pile pile, int set, int slide, double water) {
        PileTrial.Pile tried = slide < 0 ? pile : pile.set(PileControl.watts(slide));
        PileTrial.Plan goes = PileTrial.plan(tried, 293, true), lost = PileTrial.plan(tried, 293, false);
        List<PileScene.Point> curve = new ArrayList<>();
        for (int i = 0; i < goes.moments().size(); i++) curve.add(new PileScene.Point(goes.at(i).watts(), goes.at(i).xenon(), goes.at(i).fuelK(), lost.at(i).fuelK(), goes.at(i).tripped()));
        PileRules.Core core = pile.core();
        return new PileScene.View(new PileScene.Pile(7, 7, 1, pile.rods().size(), pile.withdrawn(), pile.fans().size(), pile.fans().getFirst().speed(), true, water),
                new PileScene.Desk(true, core.watts, tried.target(), core.fuelK, SEVEN.cold() - 1, PileRules.rodWorth(pile.inserted(), SEVEN.blocks()), PileRules.rodWorth(pile.reach(), SEVEN.blocks()), PileRules.xenonWorth(core.xenon),
                        PileRules.heatWorth(core.fuelK), set, slide, PileControl.settings(), pile.tripped(), true), curve, PileRules.TRIP_K, PileRules.DAMAGE_K, PileRules.VISIBLE_WATTS);
    }

    private PileSheets() {}
}
